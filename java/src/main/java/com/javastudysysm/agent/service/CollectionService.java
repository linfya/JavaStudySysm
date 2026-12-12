package com.javastudysysm.agent.service;

import com.javastudysysm.agent.dto.study.CollectionCreateRequest;
import com.javastudysysm.agent.dto.study.CollectionDetailResponse;
import com.javastudysysm.agent.dto.study.CollectionSummaryResponse;

import java.util.List;

public interface CollectionService {

    List<CollectionSummaryResponse> listCollections(Long userId);

    CollectionDetailResponse getCollectionDetail(Long userId, Long collectionId);

    CollectionDetailResponse createCollection(Long userId, CollectionCreateRequest request);

    void deleteCollection(Long userId, Long collectionId);
}
