package com.dailyflow.app.viewmodel;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.MutableLiveData;

import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.data.entity.TaskGroupEntity;
import com.dailyflow.app.data.repository.Callback;
import com.dailyflow.app.data.repository.TaskRepository;

import java.util.Collections;
import java.util.List;

/** ViewModel for the dedicated Task Groups screen and per-group task lists. */
public class TaskGroupViewModel extends AndroidViewModel {

    private final TaskRepository repository;
    private final LiveData<List<TaskGroupEntity>> groups;
    private final MutableLiveData<String> message = new MutableLiveData<>();
    private final MutableLiveData<Long> openGroupId = new MutableLiveData<>();
    private LiveData<List<TaskEntity>> currentGroupSource;

    public TaskGroupViewModel(@NonNull Application application) {
        super(application);
        repository = TaskRepository.getInstance(application);
        groups = repository.observeTaskGroups();
    }

    public LiveData<List<TaskGroupEntity>> getGroups() {
        return groups;
    }

    public LiveData<String> getMessage() {
        return message;
    }

    public LiveData<Long> getOpenGroupId() {
        return openGroupId;
    }

    public void clearMessage() {
        message.setValue(null);
    }

    public int countTasksInGroup(long groupId) {
        return repository.countTasksInGroup(groupId);
    }

    public TaskGroupEntity getGroupSync(long groupId) {
        return repository.getTaskGroupSync(groupId);
    }

    public void openGroup(long groupId) {
        openGroupId.setValue(groupId);
    }

    public void closeGroup() {
        openGroupId.setValue(null);
    }

    public void saveGroup(TaskGroupEntity group, Callback<TaskGroupEntity> callback) {
        repository.saveTaskGroup(group, new Callback<TaskGroupEntity>() {
            @Override
            public void onSuccess(TaskGroupEntity result) {
                message.setValue(getApplication().getString(R.string.group_saved));
                callback.onSuccess(result);
            }

            @Override
            public void onError(String error) {
                message.setValue(error);
                callback.onError(error);
            }
        });
    }

    public void deleteGroup(long groupId, boolean deleteTasks, Callback<Void> callback) {
        repository.deleteTaskGroup(groupId, deleteTasks, new Callback<Void>() {
            @Override
            public void onSuccess(Void result) {
                message.setValue(deleteTasks
                        ? getApplication().getString(R.string.group_deleted_with_tasks)
                        : getApplication().getString(R.string.group_deleted));
                if (Boolean.TRUE.equals(openGroupId.getValue())
                        && openGroupId.getValue() == groupId) {
                    openGroupId.setValue(null);
                }
                callback.onSuccess(null);
            }

            @Override
            public void onError(String error) {
                message.setValue(error);
                callback.onError(error);
            }
        });
    }

    public void routeTask(long taskId, Long groupId, Callback<Void> callback) {
        repository.routeTask(taskId, groupId, new Callback<Void>() {
            @Override
            public void onSuccess(Void result) {
                callback.onSuccess(null);
            }

            @Override
            public void onError(String error) {
                message.setValue(error);
                callback.onError(error);
            }
        });
    }

    /** Observes the routed tasks belonging to the open group, or an empty list when none. */
    public LiveData<List<TaskEntity>> getTasksForOpenGroup() {
        final MediatorLiveData<List<TaskEntity>> result = new MediatorLiveData<>();
        result.addSource(openGroupId, groupId -> {
            if (currentGroupSource != null) {
                result.removeSource(currentGroupSource);
                currentGroupSource = null;
            }
            if (groupId == null) {
                result.setValue(Collections.emptyList());
                return;
            }
            currentGroupSource = repository.observeTasksForGroup(groupId);
            result.addSource(currentGroupSource, tasks -> {
                result.setValue(tasks == null ? Collections.emptyList() : tasks);
            });
        });
        return result;
    }
}
