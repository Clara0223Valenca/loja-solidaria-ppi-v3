package controller;

import java.io.IOException;
import java.util.Objects;
import java.util.function.Consumer;

import controller.PainelController.Sessao;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import model.dao.UsuarioDAO;

public class LoginController {

    @FXML private TextField usuario;
    @FXML private PasswordField senha;
    @FXML private Label erro;

    private final UsuarioDAO usuarios = new UsuarioDAO();
    private Consumer<Sessao> aoEntrar;

    public static void abrir(Stage janela, Consumer<Sessao> aoEntrar) throws IOException {
        var url = Objects.requireNonNull(
                LoginController.class.getResource("/view/login.fxml"),
                "Arquivo login.fxml não encontrado");

        var loader = new FXMLLoader(url);
        Parent raiz = loader.load();

        LoginController controller = loader.getController();
        controller.aoEntrar = Objects.requireNonNull(aoEntrar);
        janela.setScene(new Scene(raiz, 1120, 690));
        Platform.runLater(controller.usuario::requestFocus);
    }

    @FXML
    private void entrar() {
        String nome = usuario.getText().strip();
        String texto = senha.getText();

        if (nome.isEmpty() || texto.isEmpty()) {
            mostrarErro("Informe o usuário e a senha.");
            return;
        }

        try {
            usuarios.autenticar(nome, texto).ifPresentOrElse(
                    encontrado -> {
                        mostrarErro("");
                        senha.clear();
                        aoEntrar.accept(new Sessao(encontrado.id(), encontrado.nome()));
                    },
                    () -> {
                        mostrarErro("Usuário ou senha incorretos.");
                        senha.clear();
                        senha.requestFocus();
                    });
        } catch (IllegalStateException e) {
            mostrarErro(e.getMessage());
        }
    }

    private void mostrarErro(String texto) {
        erro.setText(texto);
        erro.setVisible(!texto.isEmpty());
        erro.setManaged(!texto.isEmpty());
    }
}