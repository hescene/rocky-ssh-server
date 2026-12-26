package cn.syo.trigger.ws;

import cn.syo.domain.user.context.AuthContext;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public final class ClientIdentity {
    private ClientIdentity() {}

    public static String required(String device) {
        Long user = AuthContext.userId();
        if (user == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return key(device, user);
    }

    public static String key(String device, Long user) {
        if (device == null || !device.matches("[a-zA-Z0-9_-]{1,128}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        return user == null ? "guest:" + device : device + "-" + user;
    }
}
