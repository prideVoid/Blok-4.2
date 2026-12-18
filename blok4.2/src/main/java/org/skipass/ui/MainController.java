package org.skipass.ui;

import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import org.skipass.billing.Billing;
import org.skipass.exception.*;
import org.skipass.model.*;

import java.util.List;
import java.util.stream.Collectors;

public class MainController {

    @FXML private TableView<SkiPass> subscriptionsTable;
    @FXML private TableColumn<SkiPass, String> emailCol;
    @FXML private TableColumn<SkiPass, String> phoneCol;
    @FXML private TableColumn<SkiPass, String> ownerCol;
    @FXML private TableColumn<SkiPass, String> typeCol;
    @FXML private TableColumn<SkiPass, String> planCol;
    @FXML private TableColumn<SkiPass, Double> priceCol;
    @FXML private TableColumn<SkiPass, Double> balanceCol;
    @FXML private TableColumn<SkiPass, String> optionsCol;

    @FXML private TextField payEmailField;
    @FXML private TextField depositField;

    @FXML private TextField emailField;
    @FXML private TextField phoneField;
    @FXML private TextField ownerField;
    @FXML private ComboBox<String> typeCombo;
    @FXML private ComboBox<String> planCombo;
    @FXML private TextField priceField;
    @FXML private TextField balanceField;
    @FXML private TextField licensesField;

    @FXML private CheckBox cb4k;
    @FXML private CheckBox cbNoAds;
    @FXML private CheckBox cbCloud;

    @FXML private Label totalClientsLabel;
    @FXML private Label potentialRevenueLabel;
    @FXML private Label paidRevenueLabel;

    private Billing billing;
    private final ObservableList<SkiPass> tableData = FXCollections.observableArrayList();

    public void setBilling(Billing billing) {
        this.billing = billing;
        refreshData();
    }

    @FXML
    public void initialize() {
        typeCombo.setItems(FXCollections.observableArrayList("USER", "CORPORATE"));
        typeCombo.setValue("USER");
        planCombo.setItems(FXCollections.observableArrayList("1day", "3days", "morning"));
        planCombo.setValue("1day");

        typeCombo.valueProperty().addListener((obs, oldVal, newVal) -> {
            boolean isCorp = "CORPORATE".equals(newVal);
            licensesField.setDisable(!isCorp);
            if (!isCorp) licensesField.setText("1");
        });

        subscriptionsTable.getSelectionModel().selectedItemProperty().addListener((obs, oldSel, newSel) -> {
            if (newSel != null && newSel.getEmail() != null) {
                payEmailField.setText(newSel.getEmail());
            }
        });

        emailCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getEmail()));
        phoneCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getPhone() != null ? c.getValue().getPhone() : "-"));
        ownerCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getOwnerName()));
        typeCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue() instanceof CorporateSubscription ? "Корпоративная" : "Личная"));
        planCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getName()));
        priceCol.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue().calculateBillingPrice()));
        balanceCol.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue().getBalance()));

        optionsCol.setCellValueFactory(c -> {
            List<InstructorBooking> opts = c.getValue().getInstructorBookings();
            if (opts == null || opts.isEmpty()) return new SimpleStringProperty("-");
            return new SimpleStringProperty(opts.stream().map(b -> b.getInstructor().getName()).collect(Collectors.joining(", ")));
        });

        subscriptionsTable.setItems(tableData);
    }

    @FXML
    private void handleRegister() {
        try {
            String email = emailField.getText().trim();
            if (email.isEmpty()) throw new InvalidSubscriptionException("Email не может быть пустым!");

            String phone = phoneField.getText().trim();
            String owner = ownerField.getText().trim();
            String type = typeCombo.getValue();
            String plan = planCombo.getValue();
            double basePrice = Double.parseDouble(priceField.getText().trim());
            double initialBalance = Double.parseDouble(balanceField.getText().trim());

            SkiPass sub;
            if ("CORPORATE".equals(type)) {
                int licenses = Integer.parseInt(licensesField.getText().trim());
                sub = new CorporateSubscription(owner, plan, basePrice, plan, licenses);
            } else {
                sub = new UserSubscription(owner, plan, basePrice, plan);
            }

            sub.setPhone(phone.isEmpty() ? null : phone);
            if (initialBalance > 0) sub.deposit(initialBalance);

            // Мапим чекбоксы на инструкторов (как опции)
            if (cb4k.isSelected()) sub.hireInstructor(new Instructor("4K Ultra HD", 200.0), 1);
            if (cbNoAds.isSelected()) sub.hireInstructor(new Instructor("Без рекламы", 100.0), 1);
            if (cbCloud.isSelected()) sub.hireInstructor(new Instructor("Облачное хранилище", 150.0), 1);

            billing.registerSubscription(email, sub);
            clearForm();
            refreshData();
            showAlert(Alert.AlertType.INFORMATION, "Успех", "Подписка для " + email + " зарегистрирована!");

        } catch (NumberFormatException e) {
            showAlert(Alert.AlertType.WARNING, "Ошибка ввода", "Проверьте корректность чисел (цена, баланс, лицензии).");
        } catch (InvalidSubscriptionException | DuplicateSubscriptionException | InvalidEmailException e) {
            showAlert(Alert.AlertType.ERROR, "Ошибка регистрации", e.getMessage());
        }
    }

    @FXML
    private void handlePay() {
        try {
            String email = payEmailField.getText().trim();
            if (email.isEmpty()) {
                showAlert(Alert.AlertType.WARNING, "Внимание", "Выберите клиента в таблице или введите Email.");
                return;
            }
            billing.processPaymentByEmail(email);
            refreshData();
            showAlert(Alert.AlertType.INFORMATION, "Оплата проведена", "Оплата для " + email + " успешно выполнена.");
        } catch (SubscriptionNotFoundException | InsufficientFundsException | InvalidEmailException e) {
            showAlert(Alert.AlertType.ERROR, "Ошибка оплаты", e.getMessage());
        }
    }

    @FXML
    private void handleDeposit() {
        try {
            String email = payEmailField.getText().trim();
            if (email.isEmpty()) {
                showAlert(Alert.AlertType.WARNING, "Внимание", "Выберите клиента или введите Email для пополнения.");
                return;
            }
            double amount = Double.parseDouble(depositField.getText().trim());
            billing.depositByEmail(email, amount);
            refreshData();
            showAlert(Alert.AlertType.INFORMATION, "Успех", "Баланс пополнен на " + amount + " руб.");
        } catch (NumberFormatException e) {
            showAlert(Alert.AlertType.WARNING, "Ошибка ввода", "Введите корректную сумму пополнения.");
        } catch (SubscriptionNotFoundException e) {
            showAlert(Alert.AlertType.ERROR, "Ошибка", e.getMessage());
        }
    }

    private void refreshData() {
        if (billing == null) return;
        tableData.setAll(billing.getAllSubscriptions());
        totalClientsLabel.setText("Клиентов: " + billing.getRegisteredCount());
        potentialRevenueLabel.setText(String.format("Потенциальная выручка: %.2f руб.", billing.calculateTotalRevenue()));
        paidRevenueLabel.setText(String.format("Фактическая выручка: %.2f руб.", billing.getPaidRevenue()));
    }

    private void clearForm() {
        emailField.clear();
        phoneField.clear();
        ownerField.clear();
        priceField.clear();
        balanceField.setText("0");
        licensesField.setText("1");
        cb4k.setSelected(false);
        cbNoAds.setSelected(false);
        cbCloud.setSelected(false);
    }

    private void showAlert(Alert.AlertType type, String title, String message) {
        Alert alert = new Alert(type);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }
}