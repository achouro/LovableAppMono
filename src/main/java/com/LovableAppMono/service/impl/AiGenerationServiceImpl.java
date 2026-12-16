package com.LovableAppMono.service.impl;

import com.LovableAppMono.entity.*;
import com.LovableAppMono.enums.ChatEventType;
import com.LovableAppMono.enums.MessageRole;
import com.LovableAppMono.error.ResourceNotFoundException;
import com.LovableAppMono.llm.LlmResponseParser;
import com.LovableAppMono.llm.Prompt;
import com.LovableAppMono.llm.advisors.FileTreeContextAdvisor;
import com.LovableAppMono.llm.tools.CodeGenerationTools;
import com.LovableAppMono.repository.*;
import com.LovableAppMono.security.AuthUtil;
import com.LovableAppMono.service.AiGenerationService;
import com.LovableAppMono.service.ProjectFileService;
import com.LovableAppMono.service.UsageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.scheduler.Schedulers;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Slf4j
public class AiGenerationServiceImpl implements AiGenerationService {

    private final ChatClient chatClient;
    private final AuthUtil authUtil;

    private final UserRepository userRepository;
    private final ProjectRepository projectRepository;
    private final ChatSessionRepository chatSessionRepository;
    private final ProjectFileService projectFileService;

    private final ChatMessageRepository chatMessageRepository;
    private final ChatEventRepository chatEventRepository;
    private final UsageService usageService;

    private static final Pattern FILE_TAG_PATTERN = Pattern.compile("<file path=\"([^\"]+)\">(.*?)</file>", Pattern.DOTALL);

    private final FileTreeContextAdvisor fileTreeContextAdvisor;

    private final LlmResponseParser llmResponseParser;



    @Override
    @PreAuthorize("@security.canEditProject(#projectId)")
    public Flux<String> streamResponse(String message, Long projectId) {

        Long userId= authUtil.getCurrentUserId();;

        ChatSession chatSession= createChatSessionIfNotExists(projectId, userId);

        Map<String, Object> advisorParams= Map.of("userId", userId, "projectId", projectId);

        StringBuilder stringBuilder= new StringBuilder();

        CodeGenerationTools codeGenerationTools = new CodeGenerationTools(projectFileService, projectId);

        //mutable containers
        AtomicReference<Long> startTime = new AtomicReference<>(System.currentTimeMillis());
        AtomicReference<Long> endTime = new AtomicReference<>(0L);

        AtomicReference<Usage> usageReference = new AtomicReference<>();


        return chatClient.prompt()
                .system(Prompt.CODE_GENERATION_SYSTEM_PROMPT) //"SYSTEM_PROMPT_INPUT"
                .user( message)//"USER_MESSAGE"
                .advisors(advisorSpec -> {
                        advisorSpec.params(advisorParams);
                        advisorSpec.advisors(fileTreeContextAdvisor);})
                //.tools(codeGenerationTools)
                .stream()
                .chatResponse()
                .mapNotNull(chatResponse -> {


                        if(chatResponse.getResult()==null || chatResponse.getResult().getOutput()==null){
                            return null;}

                        return chatResponse.getResult().getOutput().getText();} )
                .filter(content -> !content.isEmpty())
                .doOnNext(content -> {
                    if (!content.isEmpty() && endTime.get() == 0) { // first non-empty chunk received
                        endTime.set(System.currentTimeMillis());
                    }
                    stringBuilder.append(content);
                })
                .doOnComplete(()->{
                    Schedulers.boundedElastic()
                              .schedule(()->{

                    long duration = (endTime.get() - startTime.get()) /  1000;
                    finalizeChats(message, chatSession, stringBuilder.toString(), duration, usageReference.get());});
                })
                .doOnError(error->log.error("Error while streaming project with ID:"+projectId))
                ;
    }

    private void finalizeChats(String userMessage, ChatSession chatSession, String fullText, long duration, Usage usage) {

        Long projectId = chatSession.getProject().getId();

        int promptTokens = (usage != null && usage.getPromptTokens() != null)
                ? usage.getPromptTokens()
                : 0;
        int completionTokens = (usage != null && usage.getCompletionTokens() != null)
                ? usage.getCompletionTokens()
                : 0;
        int totalTokens = (usage != null && usage.getTotalTokens() != null)
                ? usage.getTotalTokens()
                : (promptTokens + completionTokens);

        if (totalTokens > 0) {
            usageService.recordTokenUsage(chatSession.getUser().getId(), totalTokens);
        }

        chatMessageRepository.save(
                ChatMessage.builder()
                        .chatSession(chatSession)
                        .role(MessageRole.USER)
                        .content(userMessage)
                        .tokensUsed(promptTokens)
                        .build());

        ChatMessage assistantChatMessage = ChatMessage.builder()
                .chatSession(chatSession)
                .role(MessageRole.ASSISTANT)
                .content(fullText)
                .tokensUsed(completionTokens)
                .build();

        assistantChatMessage = chatMessageRepository.save(assistantChatMessage);

        List<ChatEvent> chatEventList = llmResponseParser.parseChatEvents(fullText, assistantChatMessage);

        chatEventList.addFirst(ChatEvent.builder()
                .type(ChatEventType.THOUGHT)
                .chatMessage(assistantChatMessage)
                .content("Thinking for " + duration + " seconds...")
                .sequenceOrder(0)
                .build());

        chatEventList.stream()
                .filter(chatEvent -> chatEvent.getType() == ChatEventType.FILE_EDIT)
                .forEach(chatEvent -> projectFileService.saveFile(projectId, chatEvent.getFilePath(), chatEvent.getContent()));

        chatEventRepository.saveAll(chatEventList);
    }


    private void parseAndSaveFiles(String fullResponse, Long projectId) {

        Matcher matcher =FILE_TAG_PATTERN.matcher(fullResponse);

        while(matcher.find()){
            String filePath=matcher.group(1);
            String fileContent= matcher.group(2).trim();

            projectFileService.saveFile(projectId, filePath, fileContent);

        }


//        String dummy= """
//                <message>
//                    Reading files and generating code.
//                </message>
//                <file path>
//                    Import App from './App.jsx'.
//                    ....
//                </file path>
//                """;
    }


    private ChatSession createChatSessionIfNotExists(Long projectId, Long userId) {

        ChatSessionId chatSessionId = new ChatSessionId(projectId, userId);
        ChatSession chatSession=chatSessionRepository.findById(chatSessionId).orElse(null);

        if(chatSession==null) {


            User user = userRepository.findById(userId)
                    .orElseThrow(() -> new ResourceNotFoundException("User", userId.toString()));

            Project project = projectRepository.findById(projectId)
                    .orElseThrow(() -> new ResourceNotFoundException("Project", projectId.toString()));


             chatSession = ChatSession.builder()
                    .id(chatSessionId)
                    .user(user)
                    .project(project)
                    .createdAt(Instant.now())
                    .build();

            chatSessionRepository.save(chatSession);

        }
        return chatSession;


    }
}
