package org.skipass;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import org.skipass.billing.Billing;
import org.skipass.repository.SubscriptionRepository;
import org.skipass.service.impl.EmailNotification;
import org.skipass.ui.MainController;

public class SkiPassApp extends Application {

    // та же БД, что и в консольном Main (лабораторная 4.1)
    private static final String JDBC_URL = "jdbc:h2:./data/skipass_db";
    private static final String DB_USER = "sa";
    private static final String DB_PASSWORD = "";

    private Billing billing;

    @Override
    public void init() {
        SubscriptionRepository repository = new SubscriptionRepository(JDBC_URL, DB_USER, DB_PASSWORD);
        repository.initDatabase();
        this.billing = new Billing(new EmailNotification(), repository);
    }

    @Override
    public void start(Stage primaryStage) throws Exception {
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/view/main_view.fxml"));
        Parent root = loader.load();

        MainController controller = loader.getController();
        controller.setBilling(billing);

        primaryStage.setTitle("SkiPass — управление подписками");
        primaryStage.setScene(new Scene(root));
        primaryStage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
