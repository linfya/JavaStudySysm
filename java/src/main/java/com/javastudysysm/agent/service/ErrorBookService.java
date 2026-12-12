package com.javastudysysm.agent.service;

import com.javastudysysm.agent.dto.study.ErrorBookItemCreateRequest;
import com.javastudysysm.agent.dto.study.ErrorBookItemDetailResponse;
import com.javastudysysm.agent.dto.study.ErrorBookItemResponse;
import com.javastudysysm.agent.dto.study.ErrorBookItemUpdateRequest;

import java.util.List;

public interface ErrorBookService {

    ErrorBookItemResponse createItem(Long userId, ErrorBookItemCreateRequest request);

    List<ErrorBookItemResponse> listItems(Long userId);

    ErrorBookItemDetailResponse getItemDetail(Long userId, Long itemId);

    ErrorBookItemDetailResponse updateItem(Long userId, Long itemId, ErrorBookItemUpdateRequest request);

    void deleteItem(Long userId, Long itemId);
}
