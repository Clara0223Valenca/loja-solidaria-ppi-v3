package controller;

import java.util.function.Consumer;

import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;

public class CabecalhoController {

    public enum Pagina { INICIO, DOACOES, EMPRESTIMOS, ESTATISTICAS }

    @FXML private ToggleGroup navegacao;
    @FXML private MenuItem usuarioItem;

    private Consumer<Pagina> aoNavegar;
    private Runnable aoSair;

    void configurar(String usuario, Consumer<Pagina> aoNavegar, Runnable aoSair) {
        usuarioItem.setText(usuario);
        this.aoNavegar = aoNavegar;
        this.aoSair = aoSair;
    }

    void marcarPagina(Pagina pagina) {
        for (var item : navegacao.getToggles()) {
            if (pagina.name().equals(item.getUserData())) {
                navegacao.selectToggle(item);
                return;
            }
        }
    }

    @FXML
    private void navegar(ActionEvent evento) {
        var botao = (ToggleButton) evento.getSource();
        var pagina = Pagina.valueOf((String) botao.getUserData());

        marcarPagina(pagina);
        aoNavegar.accept(pagina);
    }

    @FXML
    private void sair() {
        aoSair.run();
    }
}
