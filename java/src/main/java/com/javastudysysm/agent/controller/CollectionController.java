package com.javastudysysm.agent.controller;

import com.javastudysysm.agent.dto.common.ApiResponse;
import com.javastudysysm.agent.dto.study.CollectionCreateRequest;
import com.javastudysysm.agent.dto.study.CollectionDetailResponse;
import com.javastudysysm.agent.dto.study.CollectionSummaryResponse;
import com.javastudysysm.agent.service.AuthService;
import com.javastudysysm.agent.service.CollectionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/collections")
@RequiredArgsConstructor
public class CollectionController {

    private final CollectionService collectionService;
    private final AuthService authService;

    @GetMapping
    public ApiResponse<List<CollectionSummaryResponse>> listCollections() {
        Long userId = authService.getCurrentSession().getUserId();
        return ApiResponse.success(collectionService.listCollections(userId));
    }

    @GetMapping("/{collectionId}")
    public ApiResponse<CollectionDetailResponse> getCollectionDetail(@PathVariable Long collectionId) {
        Long userId = authService.getCurrentSession().getUserId();
        return ApiResponse.success(collectionService.getCollectionDetail(userId, collectionId));
    }

    @PostMapping
    public ApiResponse<CollectionDetailResponse> createCollection(@Valid @RequestBody CollectionCreateRequest request) {
        Long userId = authService.getCurrentSession().getUserId();
        return ApiResponse.success(collectionService.createCollection(userId, request));
    }

    @DeleteMapping("/{collectionId}")
    public ApiResponse<Void> deleteCollection(@PathVariable Long collectionId) {
        Long userId = authService.getCurrentSession().getUserId();
        collectionService.deleteCollection(userId, collectionId);
        return ApiResponse.success(null);
    }
}
