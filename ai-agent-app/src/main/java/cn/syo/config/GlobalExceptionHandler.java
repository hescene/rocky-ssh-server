package cn.syo.config;

import cn.syo.types.exception.AppException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import java.util.stream.Collectors;
import cn.syo.api.response.Response;

/**
 * @author syo
 * @description 全局异常处理器
 * @date 2026-12-12 21:17
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    // 1. 自定义业务异常
    @ExceptionHandler(AppException.class)
    public Response<Void> handleBusinessException(AppException e) {
        log.warn("业务异常: code={}, msg={}", e.getCode(), e.getMessage());
        return Response.fail(e);
    }

    // 2. 参数校验异常（@Valid / @Validated 作用于 @RequestBody）
    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Response<Void> handleValidationException(MethodArgumentNotValidException ex) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .collect(Collectors.joining("; "));
        return Response.fail("400", message);
    }

    // 3. 非凡参数异常
    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Response<Void> handleIllegalArgumentException(MethodArgumentNotValidException ex) {
        return Response.fail("400", ex.getMessage());
    }

    // 4. 兜底异常，防止堆栈信息直接暴露给前端
    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public Response<Void> handleException(Exception ex) {
        log.error("系统未捕获异常", ex);
        return Response.fail("500", "系统繁忙，请稍后再试");
    }
}
