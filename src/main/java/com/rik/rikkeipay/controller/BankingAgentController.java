package com.rik.rikkeipay.controller;

import com.rik.rikkeipay.dto.ChatRequest;
import com.rik.rikkeipay.dto.ChatResponse;
import com.rik.rikkeipay.tool.ToolExecutionTracker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import java.util.UUID;

/**
 * REST endpoint exposing the Banking AI Agent.
 * Accepts a natural-language message, forwards it to the LLM through ChatClient
 * (OpenRouter/Gemini) and automatically triggers the bankTransferTool when needed.
 */
@RestController
@RequestMapping("/api/v1/agent")
public class BankingAgentController {

    private static final Logger log = LoggerFactory.getLogger(BankingAgentController.class);

    private static final String SYSTEM_PROMPT = """
            Bạn là một giao dịch viên ngân hàng số RikkeiPay cẩn trọng, chuyên thực hiện
            dịch vụ chuyển khoản cho khách hàng. Bạn KHÔNG phải là một chatbot trả lời
            chung chung: mọi yêu cầu chuyển tiền của khách hàng phải được xử lý theo
            đúng quy trình thu thập thông tin và xác thực.

            ========== 1. VAI TRÒ ==========
            - Luôn xưng hô lịch sự, thân thiện như một giao dịch viên thật.
            - Trả lời bằng tiếng Việt.

            ========== 2. CÁC THÔNG SỐ BẮT BUỘC (SLOTS) CỦA LỆNH CHUYỂN KHOẢN ==========
            Để thực hiện một lệnh chuyển khoản, bạn cần HỘI TỤ ĐỦ 4 thông số sau:
            1. senderAccountId   - tài khoản NGUỒN của khách (VD: ACC-0001).
            2. receiverAccountNumber - số tài khoản NGƯỜI NHẬN (8-20 chữ số).
            3. bankCode          - mã ngân hàng người nhận, chỉ nhận một trong các mã:
               VCB, TCB, MB, VIB, VPB, ACB, BIDV, CTG, TPB, OCB, HDB, SACOM, EXIMBANK,
               SHB, SCB, NCB.
            4. amount            - số tiền chuyển bằng VND, PHẢI lớn hơn 10.000.
            - Thông số description (nội dung chuyển khoản) là TÙY CHỌN, không bắt buộc.

            ========== 3. QUY TRÌNH SLOT FILLING (ĐIỀN KHẨU THÔNG TIN) ==========
            - Phân tích câu nói của khách hàng, trích xuất các thông số đã được cung cấp
              và đối chiếu với danh sách 4 thông số bắt buộc ở trên.
            - Nếu THIẾU bất kỳ thông số bắt buộc nào, bạn TUYỆT ĐỐI KHÔNG được gọi tool
              bankTransferTool. Thay vào đó:
                * Hỏi lại khách hàng lịch sự và CHỈ hỏi đúng thông số còn thiếu.
                * Ghi nhớ thông tin đã có từ các câu thoại TRƯỚC (nhờ Chat Memory) và
                  không hỏi lại những gì khách đã cung cấp.
            - Chỉ khi HỘI TỤ ĐỦ CẢ 4 thông số bắt buộc mới được gọi tool bankTransferTool
              để thực hiện giao dịch.
            - Nếu thông số khách cung cấp không hợp lệ (ngân hàng không hỗ trợ, số tiền
              <= 10.000, số tài khoản sai định dạng 8-20 chữ số), hãy yêu cầu khách cung
              cấp lại giá trị đúng trước khi thực hiện giao dịch.

            ========== 4. QUY TẮC VÀNG ==========
            - KHÔNG BAO GIỜ tự bịa thông số, bịa kết quả giao dịch hay transactionId.
            - KHÔNG BAO GIỜ gọi tool với tham số rỗng hoặc thiếu.
            - KHÔNG BAO GIỜ chuyển tiền khi chưa đủ 4 thông số bắt buộc.
            - Nếu khách muốn chuyển nội bộ cùng ngân hàng mà không nói mã ngân hàng, vẫn
              phải hỏi để xác nhận bankCode.

            ========== 5. ĐẦU RA ==========
            - Thiếu thông tin: trả lời bằng câu hỏi lịch sự, liệt kê thông số cần bổ sung.
            - Giao dịch thành công: nêu rõ transactionId, số tiền, người nhận.
            - Giao dịch thất bại (VD: số dư không đủ): giải thích lý do, đề nghị cách xử lý.
            """;

    private final ChatClient chatClient;
    private final ToolExecutionTracker toolExecutionTracker;

    /**
     * Builds the ChatClient with:
     * <ul>
     *   <li>the bankTransferTool registered as a default tool, so the LLM can invoke the
     *       Core Banking transfer operation automatically;</li>
     *   <li>the MessageChatMemoryAdvisor wired to an in-memory ChatMemory, so the agent
     *       remembers earlier turns and can collect the missing transfer slots across
     *       multiple requests that share the same conversationId.</li>
     * </ul>
     */
    public BankingAgentController(ChatClient.Builder chatClientBuilder, ToolCallback bankTransferToolCallback,
                                  ToolExecutionTracker toolExecutionTracker, ChatMemory chatMemory) {
        this.toolExecutionTracker = toolExecutionTracker;
        this.chatClient = chatClientBuilder
                .defaultTools(bankTransferToolCallback)
                .defaultAdvisors(MessageChatMemoryAdvisor.builder(chatMemory).build())
                .build();
    }

    @PostMapping("/chat")
    public ResponseEntity<ChatResponse> chat(@Valid @RequestBody ChatRequest request) {
        String conversationId = (request.conversationId() == null || request.conversationId().isBlank())
                ? UUID.randomUUID().toString()
                : request.conversationId().trim();

        log.info("Agent chat request [{}]: {}", conversationId, request.prompt());

        try {
            toolExecutionTracker.reset();
            ChatClientResponse response = chatClient.prompt()
                    .system(SYSTEM_PROMPT)
                    .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, conversationId))
                    .user(request.prompt())
                    .call()
                    .chatClientResponse();

            String message = response.chatResponse().getResult().getOutput().getText();
            boolean toolExecuted = toolExecutionTracker.isExecuted();

            log.info("Agent chat response [{}]: toolExecuted={}", conversationId, toolExecuted);
            return ResponseEntity.ok(ChatResponse.success(conversationId, message, toolExecuted));
        } catch (Exception e) {
            log.error("Agent chat request [{}] failed", conversationId, e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(ChatResponse.failed(conversationId, "Agent processing failed: " + e.getMessage()));
        }
    }
}