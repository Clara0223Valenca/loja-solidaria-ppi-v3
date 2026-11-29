package controller;

import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Objects;

import controller.CabecalhoController.Pagina;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.css.PseudoClass;
import javafx.scene.layout.BorderPane;

public class PainelController {

    public record Sessao(int usuarioId, String nomeUsuario) {
    }

    @FXML
    private CabecalhoController cabecalhoController;
    @FXML
    private ScrollPane inicio;
    @FXML
    private VBox modulo;
    @FXML
    private Label dataAtual;
    @FXML
    private Label tituloModulo;
    @FXML
    private Button voltarInicio;
    @FXML
    private BorderPane raizPainel;

    private Sessao sessao;
    private Runnable voltarAoLogin;
    private static final PseudoClass AMPLO = PseudoClass.getPseudoClass("amplo");

    @FXML
    private void initialize() {
        raizPainel.widthProperty().addListener(
                (obs, anterior, atual) -> raizPainel.pseudoClassStateChanged(AMPLO, atual.doubleValue() >= 1600));
    }

    public static void abrir(Stage janela, Sessao sessao, Runnable voltarAoLogin)
            throws IOException {
        var url = Objects.requireNonNull(
                PainelController.class.getResource("/view/painel.fxml"),
                "Arquivo painel.fxml não encontrado");

        var loader = new FXMLLoader(url);
        Parent raiz = loader.load();

        PainelController controller = loader.getController();
        controller.configurar(sessao, voltarAoLogin);
        janela.setScene(new Scene(raiz, 1120, 690));
    }

    private void configurar(Sessao sessao, Runnable voltarAoLogin) {
        this.sessao = sessao;
        this.voltarAoLogin = Objects.requireNonNull(voltarAoLogin);

        String usuario = this.sessao == null
                ? "Modo de teste"
                : "Usuário: " + this.sessao.nomeUsuario();

        cabecalhoController.configurar(usuario, this::navegar, this::sair);
        mostrarInicio();
    }

    private void navegar(Pagina pagina) {
        switch (pagina) {
            case INICIO -> mostrarInicio();
            case DOACOES -> mostrarModulo(pagina, "Doações");
            case EMPRESTIMOS -> mostrarModulo(pagina, "Empréstimos");
            case ESTATISTICAS -> mostrarModulo(pagina, "Estatísticas");
        }
    }

    @FXML
    private void mostrarInicio() {
        var formato = DateTimeFormatter.ofPattern(
                "d 'de' MMMM 'de' uuuu", Locale.forLanguageTag("pt-BR"));

        dataAtual.setText(LocalDate.now().format(formato));
        alternarConteudo(true);
        cabecalhoController.marcarPagina(Pagina.INICIO);
    }

    @FXML
    private void registrarEntrada() {
        mostrarModulo(Pagina.DOACOES, "Registrar entrada");
    }

    @FXML
    private void registrarSaida() {
        mostrarModulo(Pagina.DOACOES, "Registrar saída");
    }

    @FXML
    private void novoEmprestimo() {
        mostrarModulo(Pagina.EMPRESTIMOS, "Novo empréstimo");
    }

    @FXML
    private void gerarRelatorio() {
        mostrarModulo(Pagina.DOACOES, "Relatório mensal de doações");
    }

    private void mostrarModulo(Pagina pagina, String titulo) {
        tituloModulo.setText(titulo);
        alternarConteudo(false);
        cabecalhoController.marcarPagina(pagina);
        voltarInicio.requestFocus();
    }

    private void alternarConteudo(boolean exibirInicio) {
        inicio.setManaged(exibirInicio);
        inicio.setVisible(exibirInicio);
        modulo.setManaged(!exibirInicio);
        modulo.setVisible(!exibirInicio);
    }

    private void sair() {
        sessao = null;
        voltarAoLogin.run();
    }

}