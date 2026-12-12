package cn.syo.domain.user.model.dto;

import cn.syo.domain.user.model.entity.UserInfoEntity;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.LocalDate;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserInfoDTO {
    /**
     * 用户ID
     */
    private Long userId;

    /**
     * 昵称
     */
    private String nickname;

    /**
     * 头像路径
     */
    private String avatar;

    /**
     * 性别：用户性别，0-女，1-男，2-保密
     */
    private Short sex;

    /**
     * 生日
     */
    private LocalDate birthday;

    /**
     * 个性签名
     */
    private String  sign;

    /**
     * 电话
     */
    private String  phone;

    /**
     * 邮箱
     */
    private String email;

    public UserInfoEntity convertToEntity() {
        return UserInfoEntity.builder()
                .userId(userId)
                .nickname(nickname)
                .avatar(avatar)
                .sex(sex)
                .birthday(birthday)
                .sign(sign)
                .phone(phone)
                .email(email)
                .build();
    }
}
