package com.zdy.controller;


import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.zdy.common.R;
import com.zdy.domain.Employee;
import com.zdy.service.IEmployeeService;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.util.DigestUtils;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;


/**
 * <p>
 * 员工信息 前端控制器
 * </p>
 *
 * @author 迷糊小丸子
 * @since 2022-05-28
 */
@RestController
@RequestMapping("/employee")
@Slf4j
public class EmployeeController {

    @Autowired
    private IEmployeeService employeeService;

    /**
     * 5 分钟内允许的最大失败次数，达到后锁定 5 分钟
     */
    private static final int MAX_LOGIN_FAILURES = 5;

    /**
     * 失败统计窗口和锁定时长：5 分钟
     */
    private static final long LOCK_DURATION_MILLIS = TimeUnit.MINUTES.toMillis(5);

    /**
     * 登录失败记录，key 为账号，value 为失败次数和锁定信息
     */
    private static final ConcurrentHashMap<String, LoginFailure> LOGIN_FAILURES = new ConcurrentHashMap<>();

    /**
     * 员工登录
     * @param request  
     * @param employee  用户名和密码
     * @return
     */
    @PostMapping("/login")
    public R<Employee> login(HttpServletRequest request, @RequestBody Employee employee){
        String username = employee.getUsername();
        if (StringUtils.isEmpty(username) || StringUtils.isEmpty(employee.getPassword())){
            return loginError(400, "用户名或密码不能为空");
        }

        //1.检查账号是否处于锁定状态
        LoginFailure failure = LOGIN_FAILURES.get(username);
        if (failure != null){
            long now = System.currentTimeMillis();
            if (failure.lockUntil > now){
                long remainMinutes = (failure.lockUntil - now + 59999) / 60000;
                return loginError(4001, "密码错误次数过多，账号已锁定，请" + remainMinutes + "分钟后重试");
            }
            //锁定已过期，清除旧记录
            if (now - failure.windowStart >= LOCK_DURATION_MILLIS){
                LOGIN_FAILURES.remove(username, failure);
            }
        }

        //2.将页面提交的密码进行MD5加密处理
        String password = employee.getPassword();
        password = DigestUtils.md5DigestAsHex(password.getBytes(StandardCharsets.UTF_8));

        //3.根据页面提交的用户名进行查询数据库
        LambdaQueryWrapper<Employee> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(Employee::getUsername, username);
        //进行查找
        Employee emp = employeeService.getOne(queryWrapper);

        //4.判断是否查询到
        if (emp == null){
            return loginFailed(username);
        }

        //5.查询到，进行密码对比
        if (!emp.getPassword().equals(password)){
            return loginFailed(username);
        }

        //6.查看员工状态 状态 0:禁用，1:正常
        if (emp.getStatus() == 0){
            return R.error("账号已禁用~~~~");
        }

        //7.登录成功，清除该账号的失败次数，将员工的id存入到session并返回登陆成功结果
        LOGIN_FAILURES.remove(username);
        request.getSession().setAttribute("employee",emp.getId());
        R<Employee> result = R.success(emp);
        result.setCode(200);
        return result;
    }

    /**
     * 按约定返回登录业务码：400 参数为空，4001 密码错误/登录失败
     */
    private R<Employee> loginError(int code, String message){
        R<Employee> result = R.error(message);
        result.setCode(code);
        return result;
    }

    /**
     * 记录一次登录失败，达到最大次数后锁定账号
     * @param username 登录账号
     * @return 失败提示
     */
    private R<Employee> loginFailed(String username){
        LoginFailure failure = LOGIN_FAILURES.compute(username, (key, old) -> {
            long now = System.currentTimeMillis();
            if (old == null || now - old.windowStart >= LOCK_DURATION_MILLIS){
                return new LoginFailure(1, now, 0L);
            }
            int count = old.count + 1;
            long lockUntil = count >= MAX_LOGIN_FAILURES ? now + LOCK_DURATION_MILLIS : 0L;
            return new LoginFailure(count, old.windowStart, lockUntil);
        });

        log.info("账号[{}]登录失败，5分钟内第{}次", username, failure.count);
        if (failure.lockUntil > 0){
            return loginError(4001, "密码错误次数过多，账号已锁定5分钟");
        }
        return loginError(4001, "用户名或密码错误，还可尝试" + (MAX_LOGIN_FAILURES - failure.count) + "次");
    }

    /**
     * 账号的登录失败记录
     */
    private static class LoginFailure{
        private final int count;
        private final long windowStart;
        private final long lockUntil;

        private LoginFailure(int count, long windowStart, long lockUntil){
            this.count = count;
            this.windowStart = windowStart;
            this.lockUntil = lockUntil;
        }
    }

    /**
     * 员工退出
     * @param request
     * @return
     */
    @PostMapping("/logout")
    public R<String> logout(HttpServletRequest request){
        //清理session中保存的当前登录的id
        request.getSession().removeAttribute("employee");
        return R.success("退出成功");
    }

    /**
     * 新增员工
     * @param employee
     * @return
     */
    @PostMapping()
    public R<String> save(HttpServletRequest request, @RequestBody Employee employee){

        //为员工添加初始密码,并进行md5加密
        employee.setPassword(DigestUtils.md5DigestAsHex("123456".getBytes(StandardCharsets.UTF_8)));

//        //为员工设置创建、修改时间
//        employee.setCreateTime(LocalDateTime.now());
//        employee.setUpdateTime(LocalDateTime.now());
//        //为员工设置创建、修改人，人为session 中的数据
//        employee.setCreateUser((Long) request.getSession().getAttribute("employee"));
//        employee.setUpdateUser((Long) request.getSession().getAttribute("employee"));

        employeeService.save(employee);
        return R.success("新增员工成功！");
    }


    /**
     * 员工管理分页查询
     * @param page
     * @param pageSize
     * @param name
     * @return
     */
    @GetMapping("/page")
    public R<Page> page(int page, int pageSize, String name){

        Page<Employee> pageInfo = new Page<>(page,pageSize);

        //进行条件查询，并根据更改时间进行排序
        LambdaQueryWrapper<Employee> lqw = new LambdaQueryWrapper<>();
        lqw.like(StringUtils.isNotEmpty(name),Employee::getName,name);
        lqw.orderByDesc(Employee::getUpdateTime);

        //page会自动封装到pageInfo 中，则不必再生成一个变量
        employeeService.page(pageInfo, lqw);

        return R.success(pageInfo);
    }


    /**
     * 根据id修改员工信息
     * @param employee
     * @return
     */
    @PutMapping()
    public R<String> update(HttpServletRequest request,@RequestBody Employee employee){

//        long id = Thread.currentThread().getId();
//        log.info("线程的id为：{}",id);

        //获取修改者的id
        Long emp = (Long) request.getSession().getAttribute("employee");

//        //设置员工的修改时间、修改者
//        employee.setUpdateTime(LocalDateTime.now());
//        employee.setUpdateUser(emp);

        //执行修改操作
        //根据id 进行修改操作，有则改之，无则不改
        employeeService.updateById(employee);

        return R.success("员工信息修改成功");
    }

    /**
     * 根据id查询数据
     * @param id
     * @return
     */
    @GetMapping("{id}")
    public R<Employee> getById(@PathVariable long id){
        Employee employee = employeeService.getById(id);
        if (employee != null){
            return R.success(employee);
        }
        return R.error("未找到该员工");
    }

}

