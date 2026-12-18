package org.skipass.service.impl;

import org.skipass.service.NotificationService;

public class SmsNotification implements NotificationService {

    @Override
    public void sendNotification(String message, String recipient) {
        boolean validNumber = recipient != null && recipient.matches("^(\\+7|8)\\d{10}$");
        if (!validNumber) {
            throw new IllegalArgumentException("Некорректный номер телефона: '" + recipient + "'");
        }
        System.out.println("[SMS] На номер " + recipient + " отправлено сообщение: " + message);
    }
}
