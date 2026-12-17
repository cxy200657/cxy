package com.shiguang.takeout.controller;

import com.shiguang.takeout.common.Result;
import com.shiguang.takeout.entity.Employee;
import com.shiguang.takeout.service.EmployeeService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 管理端账号创建接口
 *
 * 这就是管理端的「注册」入口：由已登录的管理员在后台新增一个员工账号。
 * 和用户端的自助注册不同 —— 管理端不允许自己注册自己，
 * 只能由已有管理员开通，这是权限上的基本要求。
 *
 * 这个接口需要令牌（不在 excludePathPatterns 里），
 * 所以它也顺带演示了「带令牌才能调用受保护接口」。
 */
@RestController
@RequestMapping("/admin")
@RequiredArgsConstructor
public class EmployeeController {

    private final EmployeeService employeeService;

    /**
     * 新增员工账号
     *
     * 请求体示例：
     * {
     *   "username": "wangwu",
     *   "password": "123456",
     *   "name": "王五",
     *   "phone": "13800000002",
     *   "role": "EMPLOYEE"
     * }
     */
    @PostMapping("/employee")
    public Result<Void> save(@RequestBody Employee employee) {
        employeeService.save(employee);
        return Result.success("账号创建成功", null);
    }

    /**
     * 按编号查询账号
     *
     * 路径里的 {id} 通过 @PathVariable 绑定到方法参数。
     * 返回前 service 会抹掉密码哈希，不会把密码泄露给前端。
     */
    @GetMapping("/employee/{id}")
    public Result<Employee> getById(@PathVariable Long id) {
        return Result.success(employeeService.getById(id));
    }

    /**
     * 条件查询员工列表
     *
     * name 和 status 都是可选参数（required = false）：
     *   都不传           → 查全部
     *   只传 name        → 按姓名模糊查
     *   只传 status      → 按状态精确查
     *   name 和 status   → 两个条件同时生效
     *
     * 动态拼接由 EmployeeMapper.xml 里的 <where> + <if> 完成。
     */
    @GetMapping("/employees")
    public Result<List<Employee>> list(
            @RequestParam(required = false) String name,
            @RequestParam(required = false) Integer status) {
        return Result.success(employeeService.list(name, status));
    }


    @PutMapping("/employees/disable")
    public Result<Void> batchDisable(@RequestBody List<Long> ids) {
        employeeService.batchDisable(ids);
        return Result.success();
    }

}
