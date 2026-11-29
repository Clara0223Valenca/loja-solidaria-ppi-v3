
//javac -cp mysql-connector-j-x.x.x.jar ../src/nome_da_sua_classe.java
//ou
//javac --module-path "F:\javafx-sdk-25.0.5\lib" --add-modules javafx.controls,javafx.fxml -cp ".\mysql-connector-j-9.7.0.jar" -d "..\bin" "..\src\Main.java"
import java.sql.SQLException;
import java.util.Objects;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.stage.Stage;
import java.io.IOException;
import model.dao.InicializadorBanco;

public class Main extends Application {

    private String statusBanco;

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void init() {
        try {
            InicializadorBanco.inicializar();
            statusBanco = "MySQL conectado. Banco e tabelas prontos.";
        } catch (IOException | SQLException e) {
            statusBanco = "Falha ao preparar o banco. Veja o console do VSCode.";
            e.printStackTrace();
        }
    }

    @Override
    public void start(Stage janela) throws Exception {
        var loader = new FXMLLoader(Objects.requireNonNull(
                Main.class.getResource("/view/base.fxml"), "Arquivo base.fxml ausente"));

        Parent raiz = loader.load();
        Label status = (Label) loader.getNamespace().get("statusBanco");
        status.setText(statusBanco);

        janela.setTitle("Loja Solidária Irmã Dulce");
        janela.setScene(new Scene(raiz, 640, 320));
        janela.show();
    }

}