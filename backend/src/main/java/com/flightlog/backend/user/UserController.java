package com.flightlog.backend.user;

import com.flightlog.backend.common.web.PageResponse;
import com.flightlog.backend.common.web.Pagination;
import com.flightlog.backend.common.web.ProtectedApi;
import com.flightlog.backend.common.web.SuccessfulResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(value = "/api/users", produces = "application/json")
@Tag(name = "Users")
@ProtectedApi
public class UserController {
    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    @Operation(summary = "List users (administrator only)")
    @SuccessfulResponse(errors = {403})
    @Pagination
    public PageResponse<UserResponse> list(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return userService.list(page, size);
    }

    @PatchMapping("/{id}/role")
    @Operation(summary = "Change a user role (administrator only)")
    @SuccessfulResponse(errors = {403, 404, 409})
    public UserResponse changeRole(@PathVariable Long id, @Valid @RequestBody RoleChangeRequest request) {
        return userService.changeRole(id, request);
    }
}