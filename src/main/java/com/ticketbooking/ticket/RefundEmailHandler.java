package com.ticketbooking.ticket;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

import com.ticketbooking.common.outbox.OutboxHandler;
import com.ticketbooking.common.outbox.OutboxMessage;

import tools.jackson.databind.json.JsonMapper;

@Component
class RefundEmailHandler implements OutboxHandler {
    static final String TYPE = "BOOKING_REFUNDED";

    private final JavaMailSender mail;
    private final JsonMapper json;
    private final String from;

    RefundEmailHandler(JavaMailSender mail, JsonMapper json,
                       @Value("${app.mail.from:no-reply@ticketbooking.local}") String from) {
        this.mail = mail;
        this.json = json;
        this.from = from;
    }

    @Override
    public String eventType() {
        return TYPE;
    }

    @Override
    public void handle(OutboxMessage message) throws Exception {
        RefundPayload p = json.readValue(message.payloadJson(), RefundPayload.class);
        String why = switch (p.reason()) {
            case "EVENT_CANCELLED" -> "sự kiện đã bị huỷ";
            case "SOLD_OUT_AFTER_EXPIRY" -> "thanh toán đến sau khi hết thời gian giữ chỗ và vé đã bán hết";
            default -> "đơn đã bị huỷ trước khi thanh toán hoàn tất";
        };
        SimpleMailMessage m = new SimpleMailMessage();
        m.setFrom(from);
        m.setTo(p.email());
        m.setSubject("Hoàn tiền đơn " + p.bookingId());
        m.setText("""
                Xin chào %s,

                Đơn %s sẽ được hoàn tiền vì %s. Chúng tôi xin lỗi vì sự bất tiện này.
                """.formatted(p.fullName(), p.bookingId(), why));
        mail.send(m);
    }
}