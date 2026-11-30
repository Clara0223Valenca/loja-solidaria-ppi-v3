
//javac -cp mysql-connector-j-x.x.x.jar ../src/nome_da_sua_classe.java
//ou
//javac --module-path "F:\javafx-sdk-25.0.5\lib" --add-modules javafx.controls,javafx.fxml -cp ".\mysql-connector-j-9.7.0.jar" -d "..\bin" "..\src\Main.java"
import java.io.IOException;
import java.sql.SQLException;
import java.util.Objects;

import controller.LoginController;
import controller.PainelController;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Label;
import javafx.stage.Stage;
import model.dao.InicializadorBanco;

public class Main extends Application {

    private boolean bancoPronto;

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void init() {
        try {
            InicializadorBanco.inicializar();
            bancoPronto = true;
        } catch (IOException | SQLException e) {
            e.printStackTrace();
        }
    }

    @Override
    public void start(Stage janela) throws IOException {
        janela.setTitle("Loja Solidária Irmã Dulce");

        if (bancoPronto) {
            mostrarLogin(janela);
        } else {
            mostrarBase(janela, "Falha ao preparar o banco. Veja o console do VS Code.");
        }

        janela.show();
    }

    private void mostrarLogin(Stage janela) {
    try {
        LoginController.abrir(janela, sessao -> abrirPainel(janela, sessao));
    } catch (IOException e) {
        e.printStackTrace();
        mostrarBase(janela, "Não foi possível abrir a tela de login.");
    }
}


private void abrirPainel(Stage janela, PainelController.Sessao sessao) {
    try {
        PainelController.abrir(janela, sessao, () -> mostrarLogin(janela));
    } catch (IOException e) {
        e.printStackTrace();
        mostrarBase(janela, "Não foi possível abrir o painel.");
    }
}

    private void mostrarBase(Stage janela, String mensagem) {
        var url = Objects.requireNonNull(
                Main.class.getResource("/view/base.fxml"),
                "Arquivo base.fxml não encontrado");

        var loader = new FXMLLoader(url);

        try {
            Parent raiz = loader.load();
            Label status = (Label) loader.getNamespace().get("statusBanco");
            status.setText(mensagem);
            janela.setScene(new Scene(raiz, 640, 320));
        } catch (IOException e) {
            e.printStackTrace();
            var alerta = new Alert(
                    Alert.AlertType.ERROR, "Status deu ruim aqui maninho");
            alerta.showAndWait();
        }
    }
}