//javac -cp mysql-connector-j-x.x.x.jar ../src/nome_da_sua_classe.java
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

public class Main extends Application{
    public static void main(String[] args)  {
        launch(args);
    }

    @Override
    public void start(Stage stg) throws Exception {
        
        // Criação de um botão
        Button btn = new Button();
        btn.setText("Clique em mim");

        // Ação do botão
        btn.setOnAction(event -> System.out.println("Olá, JavaFX!"));

        // Layout principal (StackPane centraliza o conteúdo)
        StackPane root = new StackPane();
        root.getChildren().add(btn);

        // Configuração da Cena (tamanho da janela: 300x250)
        Scene scene = new Scene(root, 300, 250);

        // Configuração do Palco (Stage)
        stg.setTitle("Minha primeira aplicação JavaFX");
        stg.setScene(scene);
        stg.show();
        
    }
}
