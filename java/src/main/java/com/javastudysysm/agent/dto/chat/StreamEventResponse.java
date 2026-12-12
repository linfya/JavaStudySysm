package com.javastudysysm.agent.dto.chat;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class StreamEventResponse {

    private String event;
    private Object data;
}