package com.ticketbooking.common.error;

/** Lỗi nghiệp vụ dự kiến trước. Ném ra (không catch rồi return false) để transaction rollback đúng. */
public class BusinessException extends RuntimeException {

    private final ErrorCode code;

    public BusinessException(ErrorCode code) {
        this(code, code.defaultMessage());
    }

    public BusinessException(ErrorCode code, String message) {
        super(message);
        this.code = code;
    }

    public ErrorCode code() {
        return code;
    }
}
