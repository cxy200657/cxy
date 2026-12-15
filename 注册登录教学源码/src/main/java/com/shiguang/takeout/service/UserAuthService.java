package com.shiguang.takeout.service;


import com.shiguang.takeout.common.BusinessException;
import com.shiguang.takeout.common.JwtUtil;
import com.shiguang.takeout.dto.UserLoginDTO;
import com.shiguang.takeout.entity.User;
import com.shiguang.takeout.mapper.UserMapper;
import com.shiguang.takeout.vo.UserLoginVO;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.Random;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
public class UserAuthService {

    private final UserMapper userMapper;
    private final JwtUtil jwtUtil;
    private final StringRedisTemplate stringRedisTemplate;

    /**
     * 发送验证码
     * 生成6位随机验证码存入Redis，控制台打印，不返回给前端
     */
    public String sendCode(String phone) {
        // 手机号格式校验
        if (phone == null || !phone.matches("^1[3-9]\\d{9}$")) {
            throw new BusinessException("手机号格式不正确");
        }
        // 生成6位验证码，不足6位前面补0
        String code = String.format("%06d", new Random().nextInt(1000000));
        String redisKey = "user:code:" + phone;
        // 存入Redis，5分钟过期
        stringRedisTemplate.opsForValue().set(redisKey, code, 5, TimeUnit.MINUTES);
        // 后端控制台输出验证码（作业查看用）
        System.out.println("手机号【" + phone + "】验证码：" + code);
        return "ok";
    }

    /**
     * 登录/注册
     * 从Redis校验验证码，校验通过删除验证码
     */
    public UserLoginVO login(UserLoginDTO dto) {
        String redisKey = "user:code:" + dto.getPhone();
        String realCode = stringRedisTemplate.opsForValue().get(redisKey);

        // 验证码不存在、过期、输入错误都抛出异常
        if (realCode == null || !realCode.equals(dto.getCode())) {
            throw new BusinessException("验证码不正确或已过期");
        }
        // 校验成功，删除验证码，防止重复使用
        stringRedisTemplate.delete(redisKey);

        // 原有逻辑不变：根据手机号查询用户，新用户自动注册
        User user = userMapper.getByPhone(dto.getPhone());
        boolean isNew = false;
        if (user == null) {
            user = new User();
            user.setPhone(dto.getPhone());
            user.setName("食光用户" + dto.getPhone().substring(7));
            userMapper.insert(user);
            isNew = true;
        }
        // 生成用户token返回
        String token = jwtUtil.createUserToken(user.getId());
        return new UserLoginVO(token, user.getId(), user.getPhone(), user.getName(), isNew);
    }

    public User getById(Long id) {
        return userMapper.getById(id);
    }
}
