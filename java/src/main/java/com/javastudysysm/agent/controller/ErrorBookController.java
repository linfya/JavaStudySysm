package com.javastudysysm.agent.controller;

import com.javastudysysm.agent.dto.common.ApiResponse;
import com.javastudysysm.agent.dto.study.ErrorBookItemCreateRequest;
import com.javastudysysm.agent.dto.study.ErrorBookItemDetailResponse;
import com.javastudysysm.agent.dto.study.ErrorBookItemResponse;
import com.javastudysysm.agent.dto.study.ErrorBookItemUpdateRequest;
import com.javastudysysm.agent.service.AuthService;
import com.javastudysysm.agent.service.ErrorBookService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/error-book/items")
@RequiredArgsConstructor
public class ErrorBookController {

    private final ErrorBookService errorBookService;
    private final AuthService authService;

    @PostMapping
    public ApiResponse<ErrorBookItemResponse> createItem(@Valid @RequestBody ErrorBookItemCreateRequest request) {
        Long userId = authService.getCurrentSession().getUserId();
        return ApiResponse.success(errorBookService.createItem(userId, request));
    }

    @GetMapping
    public ApiResponse<List<ErrorBookItemResponse>> listItems() {
        Long userId = authService.getCurrentSession().getUserId();
        return ApiResponse.success(errorBookService.listItems(userId));
    }

    @GetMapping("/{itemId}")
    public ApiResponse<ErrorBookItemDetailResponse> getItemDetail(@PathVariable Long itemId) {
        Long userId = authService.getCurrentSession().getUserId();
        return ApiResponse.success(errorBookService.getItemDetail(userId, itemId));
    }

    @PatchMapping("/{itemId}")
    public ApiResponse<ErrorBookItemDetailResponse> updateItem(@PathVariable Long itemId,
                                                               @Valid @RequestBody ErrorBookItemUpdateRequest request) {
        Long userId = authService.getCurrentSession().getUserId();
        return ApiResponse.success(errorBookService.updateItem(userId, itemId, request));
    }

    @DeleteMapping("/{itemId}")
    public ApiResponse<Void> deleteItem(@PathVariable Long itemId) {
        Long userId = authService.getCurrentSession().getUserId();
        errorBookService.deleteItem(userId, itemId);
        return ApiResponse.success(null);
    }
}
