package cn.syo.api.response;

import cn.syo.types.enums.ResponseCode;
import cn.syo.types.exception.AppException;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.io.Serializable;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Response<T> implements Serializable {

    private static final long serialVersionUID = 7000723935764546321L;

    private String code;
    private String info;
    private T data;

     static public <U> Response<U> unknown() {
        return Response.<U>builder()
                .code(ResponseCode.UN_ERROR.getCode())
                .info(ResponseCode.UN_ERROR.getInfo())
                .data(null)
                .build();
    }

    static public <U> Response<U> fail(AppException e) {
        return Response.<U>builder()
                .code(e.getCode())
                .info(e.getInfo())
                .data(null)
                .build();
    }

    static public <U> Response<U> fail(String code, String info) {
        return Response.<U>builder()
                .code(code)
                .info(info)
                .data(null)
                .build();
    }

    static public <U> Response<U> ok(U data) {
        return Response.<U>builder()
                .code(ResponseCode.SUCCESS.getCode())
                .info(ResponseCode.SUCCESS.getInfo())
                .data(data)
                .build();
    }
}
