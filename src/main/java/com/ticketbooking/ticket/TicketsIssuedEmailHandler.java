package com.ticketbooking.ticket;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

import com.ticketbooking.common.outbox.OutboxHandler;
import com.ticketbooking.common.outbox.OutboxMessage;

import jakarta.mail.internet.MimeMessage;
import tools.jackson.databind.json.JsonMapper;

/** Email HTML kèm ảnh QR nhúng (inline, "cid:") cho từng vé. */
@Component
class TicketsIssuedEmailHandler implements OutboxHandler {
    static final String TYPE = "TICKETS_ISSUED";

    private final JavaMailSender mail;
    private final JsonMapper json;
    private final String from;

    TicketsIssuedEmailHandler(JavaMailSender mail, JsonMapper json,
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
        TicketsIssuedPayload p = json.readValue(message.payloadJson(), TicketsIssuedPayload.class);
        MimeMessage mime = mail.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(mime, true, "UTF-8");     // true = multipart (có ảnh)
        helper.setFrom(from);
        helper.setTo(p.email());
        helper.setSubject("Vé của bạn – " + p.eventTitle());

        StringBuilder html = new StringBuilder("<p>Xin chào %s,</p><p>Vé cho <b>%s</b>:</p>"
                .formatted(HtmlUtils.htmlEscape(p.fullName()), HtmlUtils.htmlEscape(p.eventTitle())));
        for (TicketsIssuedPayload.Line t : p.tickets()) {
            html.append("<p>%s<br><img src=\"cid:qr-%s\" width=\"200\" height=\"200\"></p>"
                    .formatted(HtmlUtils.htmlEscape(t.ticketTypeName()), t.ticketId()));
        }
        helper.setText(html.toString(), true);
        for (TicketsIssuedPayload.Line t : p.tickets()) {      // addInline SAU setText (yêu cầu của MimeMessageHelper)
            helper.addInline("qr-" + t.ticketId(), new ByteArrayResource(QrCodes.png(t.code(), 300)), "image/png");
        }
        mail.send(mime);
    }
}