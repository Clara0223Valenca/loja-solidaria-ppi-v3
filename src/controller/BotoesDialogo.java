package controller;

import javafx.scene.control.ButtonBar;
import javafx.scene.control.DialogPane;

final class BotoesDialogo {

    private BotoesDialogo() {
    }

    static void manterOrdemDeclarada(DialogPane painel) {
        ButtonBar botoes = (ButtonBar) painel.lookup(".button-bar");
        botoes.setButtonOrder(ButtonBar.BUTTON_ORDER_NONE);
    }
}