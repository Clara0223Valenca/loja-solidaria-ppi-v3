package controller;

import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import controller.CabecalhoController.Pagina;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.StackPane;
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
    private Label dataAtual;
    @FXML
    private BorderPane raizPainel;

    @FXML private StackPane areaDoacoes;
    @FXML private DoacoesController doacoesController;
    @FXML private StackPane areaEmprestimos;
    @FXML private EmprestimosController emprestimosController;
    @FXML private StackPane areaEstatisticas;
    @FXML private EstatisticasController estatisticasController;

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
            case DOACOES -> mostrarDoacoes();
            case EMPRESTIMOS -> mostrarEmprestimos();
            case ESTATISTICAS -> mostrarEstatisticas();
        }
    }

    @FXML
    private void mostrarInicio() {
        var formato = DateTimeFormatter.ofPattern(
                "d 'de' MMMM 'de' uuuu", Locale.forLanguageTag("pt-BR"));

        dataAtual.setText(LocalDate.now().format(formato));
        mostrarSomente(inicio);
        cabecalhoController.marcarPagina(Pagina.INICIO);
    }

    @FXML
    private void registrarEntrada() {
        if (mostrarDoacoes()) {
            doacoesController.registrarEntrada();
        }
    }

    @FXML
    private void registrarSaida() {
        if (mostrarDoacoes()) {
            doacoesController.registrarSaida();
        }
    }

    @FXML
    private void novoEmprestimo() {
        if (mostrarEmprestimos()) {
            emprestimosController.abrirNovoEmprestimo();
        }
    }

    @FXML
    private void gerarRelatorio() {
        if (mostrarDoacoes()) {
            doacoesController.abrirRelatorio();
        }
    }

    private boolean mostrarEmprestimos() {
        mostrarSomente(areaEmprestimos);
        cabecalhoController.marcarPagina(Pagina.EMPRESTIMOS);
        return emprestimosController.abrir();
    }

    private void mostrarEstatisticas() {
        mostrarSomente(areaEstatisticas);
        cabecalhoController.marcarPagina(Pagina.ESTATISTICAS);
        estatisticasController.abrir();
    }

    private boolean mostrarDoacoes() {
        mostrarSomente(areaDoacoes);
        cabecalhoController.marcarPagina(Pagina.DOACOES);
        return doacoesController.abrir(sessao == null ? null : sessao.usuarioId());
    }

    private void mostrarSomente(Node selecionada) {
        for (Node pagina : List.of(inicio, areaDoacoes, areaEmprestimos, areaEstatisticas)) {
            boolean exibir = pagina == selecionada;
            pagina.setVisible(exibir);
            pagina.setManaged(exibir);
        }
    }

    private void sair() {
        sessao = null;
        voltarAoLogin.run();
    }

}