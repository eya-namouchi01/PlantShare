package com.example.plantshare.data;

/**
 * Result of an asynchronous operation (Firebase calls are asynchronous).
 *
 * @param <T> type of the value returned on success
 */
public interface Callback<T> {

    void onSuccess(T result);

    void onError(Exception e);
}
