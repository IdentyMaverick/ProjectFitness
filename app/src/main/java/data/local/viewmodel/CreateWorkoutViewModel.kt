package data.local.viewmodel

import androidx.annotation.Keep
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.grozzbear.projectfitness.data.local.entity.SetEntity
import com.grozzbear.projectfitness.data.local.entity.WorkoutEntity
import com.grozzbear.projectfitness.data.local.entity.WorkoutExerciseEntity
import com.grozzbear.projectfitness.data.local.repository.WorkoutRepository
import data.local.util.CreateWorkoutCloudPayload
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Keep
data class ExerciseDraft(
    val catalogId: String,
    val name: String,
    val bodyPart: String,
    val equipment: String,
    val secondaryMuscles: List<String> = emptyList(),
    val sets: List<SetDraft> = listOf(SetDraft(), SetDraft(), SetDraft()),
)

@Keep
data class SetDraft(val reps: Int = 10, val sets: Float = 0f, val weight: Float = 0f)

class CreateWorkoutViewModel(private val repo: WorkoutRepository) : ViewModel() {
    val catalogWorkoutList = repo.catalog.observeAllActive()

    private val _selectedExerciseIds: MutableStateFlow<Set<String>> = MutableStateFlow(emptySet())
    val selectedExerciseIds: StateFlow<Set<String>> = _selectedExerciseIds.asStateFlow()

    private val _draftExercises = MutableStateFlow<List<ExerciseDraft>>(emptyList())
    val draftExercises: StateFlow<List<ExerciseDraft>> = _draftExercises.asStateFlow()

    fun addExercise(id: String) {
        _selectedExerciseIds.update { current -> current + id }
    }

    fun removeExercise(id: String) {
        _selectedExerciseIds.update { current -> current - id }
    }

    fun onConfirmSelection() {
        viewModelScope.launch {
            val allCatalog = catalogWorkoutList.first().associateBy { it.id }
            val selectedIds = _selectedExerciseIds.value
            val currentDrafts = _draftExercises.value

            // Keep current order for exercises that remain selected.
            val kept = currentDrafts.filter { it.catalogId in selectedIds }
            val keptIds = kept.map { it.catalogId }.toSet()

            // Append newly selected exercises in selection iteration order.
            val newlyAdded =
                selectedIds
                    .filter { it !in keptIds }
                    .mapNotNull { id ->
                        val e = allCatalog[id] ?: return@mapNotNull null
                        ExerciseDraft(
                            catalogId = e.id,
                            name = e.name,
                            bodyPart = e.bodyPart,
                            equipment = e.equipment,
                            secondaryMuscles = CreateWorkoutCloudPayload.secondaryMusclesFromCatalog(e.secondaryMuscles),
                            sets = listOf(SetDraft(), SetDraft(), SetDraft()),
                        )
                    }

            _draftExercises.value = kept + newlyAdded
        }
    }

    fun removeDraftExercise(catalogId: String) {
        _draftExercises.update { list -> list.filterNot { it.catalogId == catalogId } }
        _selectedExerciseIds.update { it - catalogId }
    }

    fun moveDraftExercise(fromIndex: Int, toIndex: Int) {
        _draftExercises.update { list ->
            if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) {
                return@update list
            }
            list.toMutableList().apply {
                add(toIndex, removeAt(fromIndex))
            }
        }
    }

    fun addSetToExercise(catalogId: String) {
        _draftExercises.update { list ->
            list.map { ex ->
                if (ex.catalogId == catalogId) ex.copy(sets = ex.sets + SetDraft()) else ex
            }
        }
    }

    fun removeSetToExercise(catalogId: String, setDraft: SetDraft) {
        _draftExercises.update { list ->
            list.map { ex ->
                if (ex.catalogId == catalogId) ex.copy(sets = ex.sets - setDraft) else ex
            }
        }
    }

    fun updateSet(catalogId: String, setIndex: Int, reps: Int? = null, weight: Float? = null) {
        _draftExercises.update { list ->
            list.map { ex ->
                if (ex.catalogId != catalogId) return@map ex
                val newSets =
                    ex.sets.mapIndexed { i, s ->
                        if (i != setIndex) {
                            s
                        } else {
                            s.copy(reps = reps ?: s.reps, weight = weight ?: s.weight)
                        }
                    }
                ex.copy(sets = newSets)
            }
        }
    }

    fun saveWorkout(
        workoutId: String,
        workoutName: String,
        workoutType: String,
        workoutRating: Int,
        ownerUid: String?,
        syncState: Boolean,
        image: Int,
        onDone: () -> Unit,
        onError: (Throwable) -> Unit,
    ) {
        viewModelScope.launch {
            try {
                repo.templates.createWorkout(
                    workoutId = workoutId,
                    name = workoutName,
                    workoutType = workoutType,
                    workoutRating = workoutRating,
                    ownerUid = ownerUid,
                    syncState = syncState,
                    image = image,
                )

                val exercisesForSync = mutableListOf<WorkoutExerciseEntity>()
                val setForSync = mutableListOf<SetEntity>()

                for ((orderIndex, draft) in _draftExercises.value.withIndex()) {
                    val newExerciseId = UUID.randomUUID().toString()
                    val secondaryMuscles =
                        CreateWorkoutCloudPayload.secondaryMusclesFromCatalog(draft.secondaryMuscles)

                    repo.templates.addExercise(
                        exerciseId = newExerciseId,
                        workoutId = workoutId,
                        name = draft.name,
                        catalogExerciseId = draft.catalogId,
                        bodyPart = draft.bodyPart,
                        secondaryMuscles = secondaryMuscles,
                    )

                    exercisesForSync.add(
                        CreateWorkoutCloudPayload.exerciseForSync(
                            exerciseId = newExerciseId,
                            workoutId = workoutId,
                            name = draft.name,
                            catalogExerciseId = draft.catalogId,
                            bodyPart = draft.bodyPart,
                            secondaryMuscles = secondaryMuscles,
                            orderIndex = orderIndex,
                        ),
                    )

                    for ((index, set) in draft.sets.withIndex()) {
                        val newSetId = UUID.randomUUID().toString()
                        val newSetEntity =
                            SetEntity(
                                setId = newSetId,
                                exerciseOwnerId = newExerciseId,
                                reps = set.reps,
                                weight = set.weight,
                                note = null,
                                setIndex = index,
                            )

                        repo.templates.addSet(
                            setId = newSetId,
                            exerciseId = newExerciseId,
                            reps = newSetEntity.reps,
                            weight = newSetEntity.weight,
                            note = newSetEntity.note,
                            setIndex = index,
                        )
                        setForSync.add(newSetEntity)
                    }
                }

                val newWorkout =
                    WorkoutEntity(
                        workoutId = workoutId,
                        workoutName = workoutName,
                        workoutType = workoutType,
                        workoutRating = workoutRating,
                        ownerUid = ownerUid,
                        syncState = syncState,
                    )

                repo.templates.saveAndSyncWorkout(newWorkout, exercisesForSync, setForSync)

                onDone()
            } catch (t: Throwable) {
                onError(t)
            }
        }
    }
}
