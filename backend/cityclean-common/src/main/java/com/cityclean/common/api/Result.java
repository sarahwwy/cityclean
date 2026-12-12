package com.cityclean.common.api;

import lombok.Data;

import java.time.Instant;

@Data
public class Result<T> {
    private int code;
    private String message;
    private T data;
    private long timestamp = Instant.now().toEpochMilli();

    public static <T> Result<T> ok(T data) {
        Result<T> r = new Result<>();
        r.setCode(200);
        r.setMessage("OK");
        r.setData(data);
        return r;
    }

    public static Result<Void> ok() {
        return ok(null);
    }

    public static <T> Result<T> fail(int code, String message) {
        Result<T> r = new Result<>();
        r.setCode(code);
        r.setMessage(message);
        return r;
    }
}
