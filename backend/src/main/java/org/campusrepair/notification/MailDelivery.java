package org.campusrepair.notification;

import org.campusrepair.notification.persistence.MailQueue;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.MailSender;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class MailDelivery {
    private final MailQueue queue;
    private final TransactionTemplate transactions;
    private final MailSender sender;
    private final String from;
    private final String login;

    public MailDelivery(MailQueue queue, TransactionTemplate transactions, ObjectProvider<MailSender> sender,
            @Value("${repair.mail-from}") String from, @Value("${repair.login-url}") String login) {
        this.queue = queue;
        this.transactions = transactions;
        this.sender = sender.getIfAvailable();
        this.from = from;
        this.login = login;
    }

    @Scheduled(fixedDelay = 2000, initialDelayString = "${repair.mail-initial-delay:2000}")
    public void deliver() {
        for (int i = 0; i < 25; i++) {
            if (!Boolean.TRUE.equals(transactions.execute(status -> sendNext()))) break;
        }
    }

    private boolean sendNext() {
        var task = queue.claim();
        if (task == null) return false;
        if (sender == null || from.isBlank() || task.email() == null || task.email().isBlank()) {
            queue.finish(task.id(), "缺少邮件服务配置或收件地址");
            return true;
        }
        String event = switch (task.event()) {
            case SUPPLEMENT_REQUESTED -> "请补充报修信息";
            case VISIT_SCHEDULED -> "已安排上门";
            case VISIT_CHANGED -> "上门安排有变更";
            case ACCEPTANCE_REQUESTED -> "请验收维修结果";
        };
        var message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(task.email());
        message.setSubject("宿舍报修 " + task.order() + " " + event);
        message.setText("工单 " + task.order() + "，" + event + "。请登录查看详情 " + login);
        try {
            sender.send(message);
            queue.finish(task.id(), null);
        } catch (MailException failure) {
            queue.finish(task.id(), failure.getClass().getSimpleName());
        }
        return true;
    }
}
