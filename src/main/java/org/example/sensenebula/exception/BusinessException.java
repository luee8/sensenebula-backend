package org.example.sensenebula.exception;

/**
 * 业务异常：由全局异常处理器转换为统一响应，不向前端暴露堆栈。
 */
public class BusinessException extends RuntimeException {

    private final int code;

    public BusinessException(int code, String message) {
        super(message);
        this.code = code;
    }

    public BusinessException(String message) {
        this(400, message);
    }

    public int getCode() {
        return code;
    }
}
