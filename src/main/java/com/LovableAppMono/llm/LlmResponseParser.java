package com.LovableAppMono.llm;

import com.LovableAppMono.entity.ChatEvent;
import com.LovableAppMono.entity.ChatMessage;
import com.LovableAppMono.enums.ChatEventType;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
@Slf4j
public class LlmResponseParser {

    /**
     * Regex Breakdown:
     * Group 1: Opening Tag (<tag ...>)
     * Group 2: Tag Name (message|file|tool)
     * Group 3: Attributes part (e.g., ' path="foo"' or ' args="a,b"')
     * Group 4: Content (The stuff inside)
     * Group 5: Closing Tag (</tag>)
     */

    private static final Pattern GENERIC_TAG_PATTERN=Pattern.compile("(<(message|file|tool)([^>]*)>)([\\s\\S]*?)(</\\2>)",
                                                                       Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    private static final Pattern ATTRIBUTE_PATTERN=Pattern.compile("(path|args)=\"([^\"]+)\"");

    public List<ChatEvent> parseChatEvents(String fullResponse, ChatMessage parentMessage) {

        List<ChatEvent> events= new ArrayList<>();

        int orderCount=0;

        Matcher matcher=GENERIC_TAG_PATTERN.matcher(fullResponse);

        while(matcher.find()){
            String tagName= matcher.group(2).toLowerCase();
            String attributes=matcher.group(3);
            String content= matcher.group(4).trim();

            Map<String, String> attributeMap= extractAttributes(attributes);

            ChatEvent.ChatEventBuilder chatEventBuilder=ChatEvent.builder()
                    .chatMessage(parentMessage)
                    .content(content)
                    .sequenceOrder(orderCount++);

            switch (tagName){
                case "message"-> chatEventBuilder.type(ChatEventType.MESSAGE);

                case "file"-> { chatEventBuilder.type(ChatEventType.FILE_EDIT);
                                chatEventBuilder.filePath(attributeMap.get("path"));  }

                case "tool"->{  chatEventBuilder.type(ChatEventType.TOOL_LOG);
                                chatEventBuilder.metadata(attributeMap.get("args"));}

                default -> {continue;}

            }
            events.add(chatEventBuilder.build());
        }

        return events;
    }

    private Map<String, String> extractAttributes(String attributeString) {

        Map<String, String> attributes= new HashMap<>();

        if(attributeString ==null) return attributes;

        Matcher matcher= ATTRIBUTE_PATTERN.matcher(attributeString);

        while(matcher.find()){
            attributes.put(matcher.group(1), matcher.group(2));
        }
        return attributes;

    }
}
