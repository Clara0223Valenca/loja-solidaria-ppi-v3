package controller;

import java.io.IOException;
import java.text.Normalizer;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

import javafx.application.Platform;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;
import model.Doacao;
import model.dao.DoacaoDAO;
import model.dao.DoacaoDAO.Anotacoes;
import model.dao.DoacaoDAO.Movimento;

public class DoacoesController {

    private static final Locale PT = Locale.forLanguageTag("pt-BR");
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/uuuu", PT);
    private static final DateTimeFormatter PERIODO = DateTimeFormatter.ofPattern("MMMM 'de' uuuu", PT);
    private static final String TODOS = "Todos";
    private static final String ENTRADA = "Entrada";
    private static final String SAIDA = "Saída";
    private static final List<String> MESES = List.of(
            "Janeiro", "Fevereiro", "Março", "Abril", "Maio", "Junho",
            "Julho", "Agosto", "Setembro", "Outubro", "Novembro", "Dezembro");

    private record CategoriaMes(String nome, long quantidade) {}

    @FXML private ScrollPane rolagem;
    @FXML private Tab abaEstoque, abaRelatorio;
    @FXML private Label aviso;
    @FXML private VBox previa;
    @FXML private ComboBox<String> filtroTipo, mesRelatorio;
    @FXML private ComboBox<Integer> anoRelatorio;
    @FXML private DatePicker filtroData;
    @FXML private TextField buscaCategoria;

    @FXML private Label totalEstoque, totalEntradas, totalSaidas;
    @FXML private TableView<CategoriaMes> tabelaCategorias;
    @FXML private TableColumn<CategoriaMes, String> colNomeCategoria;
    @FXML private TableColumn<CategoriaMes, Long> colItensCategoria;
    @FXML private TableView<Movimento> tabelaRegistros;
    @FXML private TableColumn<Movimento, String> colTipo, colCategoria, colResponsavel;
    @FXML private TableColumn<Movimento, Integer> colQuantidade;
    @FXML private TableColumn<Movimento, LocalDate> colData;

    @FXML private Label avisoRelatorio, tituloRelatorio, resumoEntradas, resumoSaidas, resumoSaldo, estadoAnotacoes;
    @FXML private TextArea observacoesEntradas, observacoesAcoes;

    private final DoacaoDAO dao = new DoacaoDAO();
    private final NumberFormat numeros = NumberFormat.getIntegerInstance(PT);
    private List<String> categorias = List.of();
    private List<Movimento> movimentos = List.of();
    private Integer responsavelId;
    private YearMonth periodoDaPrevia;
    private Anotacoes anotacoesSalvas = new Anotacoes("", "");

    @FXML
    private void initialize() {
        filtroTipo.getItems().setAll(TODOS, ENTRADA, SAIDA);
        filtroTipo.setValue(TODOS);
        filtroData.setConverter(new StringConverter<>() {
            @Override public String toString(LocalDate data) {
                return data == null ? "" : DATA.format(data);
            }
            @Override public LocalDate fromString(String texto) {
                return texto == null || texto.isBlank() ? null : LocalDate.parse(texto, DATA);
            }
        });
        YearMonth atual = YearMonth.now();
        mesRelatorio.getItems().setAll(MESES);
        mesRelatorio.getSelectionModel().select(atual.getMonthValue() - 1);
        anoRelatorio.getItems().setAll(atual.getYear());
        anoRelatorio.setValue(atual.getYear());

        abaEstoque.getTabPane().getTabs().forEach(aba ->
                aba.getContent().managedProperty().bind(aba.selectedProperty()));
        abaEstoque.getTabPane().getSelectionModel().selectedItemProperty()
                .addListener((obs, anterior, abaSelecionada) -> {
                    exibir(previa, abaSelecionada == abaRelatorio && periodoDaPrevia != null);
                    if (abaSelecionada != abaRelatorio) {
                        mensagem(avisoRelatorio, "");
                    }
                    rolagem.setVvalue(0);
                });
        configurarTabelas();
        buscaCategoria.textProperty().addListener((obs, anterior, novo) -> filtrarCategorias());
        filtroTipo.valueProperty().addListener((obs, anterior, novo) -> filtrarRegistros());
        filtroData.valueProperty().addListener((obs, anterior, novo) -> filtrarRegistros());
        observacoesEntradas.textProperty().addListener((obs, anterior, novo) -> atualizarEstadoAnotacoes());
        observacoesAcoes.textProperty().addListener((obs, anterior, novo) -> atualizarEstadoAnotacoes());
    }

    private void configurarTabelas() {
        tabelaCategorias.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        tabelaRegistros.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        tabelaCategorias.setPlaceholder(new Label("Nenhuma categoria encontrada."));
        tabelaRegistros.setPlaceholder(new Label("Nenhum registro para os filtros escolhidos."));

        colNomeCategoria.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().nome()));
        colItensCategoria.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().quantidade()));
        colTipo.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(tipoExibido(c.getValue())));
        colCategoria.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(
                c.getValue().doacao().getCategoria() == null ? "Sem categoria" : c.getValue().doacao().getCategoria()));
        colQuantidade.setCellValueFactory(c -> {
            var movimento = c.getValue();
            int quantidade = movimento.doacao().getQuantidade();
            return new ReadOnlyObjectWrapper<>(ehEntrada(movimento) ? quantidade : -quantidade);
        });
        colResponsavel.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(
                c.getValue().responsavel() == null ? "Sem responsável" : c.getValue().responsavel()));
        colData.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().doacao().getData()));

        colData.setCellFactory(coluna -> new TableCell<>() {
            @Override protected void updateItem(LocalDate data, boolean vazio) {
                super.updateItem(data, vazio);
                setText(vazio || data == null ? null : DATA.format(data));
            }
        });
        colQuantidade.setCellFactory(coluna -> new TableCell<>() {
            @Override protected void updateItem(Integer valor, boolean vazio) {
                super.updateItem(valor, vazio);
                setText(vazio || valor == null ? null : (valor > 0 ? "+" : "") + numeros.format(valor));
            }
        });
        colTipo.setCellFactory(coluna -> new TableCell<>() {
            private final Label marcador = new Label();
            @Override protected void updateItem(String tipo, boolean vazio) {
                super.updateItem(tipo, vazio);
                if (vazio || tipo == null) {
                    setGraphic(null);
                    return;
                }
                marcador.setText(tipo);
                marcador.getStyleClass().setAll("label", ENTRADA.equals(tipo) ? "tipo-entrada" : "tipo-saida");
                setGraphic(marcador);
            }
        });
    }

    boolean abrir(Integer responsavelId) {
        this.responsavelId = responsavelId;
        abaEstoque.getTabPane().getSelectionModel().select(abaEstoque);
        rolagem.setVvalue(0);
        if (!atualizarDados()) {
            return false;
        }
        mensagem(aviso, "");
        return true;
    }

    private boolean atualizarDados() {
        List<Integer> anosAnotados;
        try {
            var novasCategorias = dao.listarCategorias();
            var novosMovimentos = dao.listarMovimentos();
            anosAnotados = dao.listarAnosAnotacoes();
            categorias = novasCategorias;
            movimentos = novosMovimentos;
        } catch (IllegalStateException e) {
            falha(aviso, e);
            return false;
        }
        YearMonth atual = YearMonth.now();
        totalEstoque.setText(numeros.format(saldoGeral()));
        totalEntradas.setText(numeros.format(somarPecas(atual, true)));
        totalSaidas.setText(numeros.format(somarPecas(atual, false)));
        filtrarCategorias();
        filtrarRegistros();
        atualizarAnos(anosAnotados);
        return true;
    }

    private void atualizarAnos(List<Integer> anosAnotados) {
        var anos = new TreeSet<Integer>(Comparator.reverseOrder());
        anos.add(YearMonth.now().getYear());
        anos.addAll(anoRelatorio.getItems());
        anos.addAll(anosAnotados);
        movimentos.forEach(m -> anos.add(m.doacao().getData().getYear()));
        Integer atual = anoRelatorio.getValue();
        anoRelatorio.getItems().setAll(anos);
        anoRelatorio.setValue(atual == null ? YearMonth.now().getYear() : atual);
    }

    private void filtrarCategorias() {
        String busca = normalizar(buscaCategoria.getText().strip());
        var dados = entradasPorCategoria(YearMonth.now()).entrySet().stream()
                .filter(item -> normalizar(item.getKey()).contains(busca))
                .map(item -> new CategoriaMes(item.getKey(), item.getValue()))
                .toList();
        tabelaCategorias.getItems().setAll(dados);
        tabelaCategorias.sort();
    }

    private void filtrarRegistros() {
        String tipo = filtroTipo.getValue();
        LocalDate data = filtroData.getValue();
        var dados = movimentos.stream()
                .filter(m -> tipo == null || TODOS.equals(tipo) || tipo.equals(tipoExibido(m)))
                .filter(m -> data == null || data.equals(m.doacao().getData()))
                .toList();
        tabelaRegistros.getItems().setAll(dados);
        tabelaRegistros.sort();
    }

    @FXML
    private void limparFiltros() {
        filtroTipo.setValue(TODOS);
        filtroData.setValue(null);
    }

    @FXML void registrarEntrada() { abrirFormulario(true); }

    @FXML void registrarSaida() { abrirFormulario(false); }

    @SuppressWarnings("unchecked")
    private void abrirFormulario(boolean entrada) {
        var arquivo = getClass().getResource("/view/registro-doacao.fxml");
        if (arquivo == null) {
            mensagem(aviso, "Arquivo registro-doacao.fxml não encontrado.");
            return;
        }

        FXMLLoader loader = new FXMLLoader(arquivo);
        try {
            DialogPane painel = loader.load();
            var campos = loader.getNamespace();
            Label ajuda = (Label) campos.get("ajuda");
            VBox linhaCategoria = (VBox) campos.get("linhaCategoria");
            ComboBox<String> categoria = (ComboBox<String>) campos.get("categoria");
            TextField quantidade = (TextField) campos.get("quantidade");
            Label erro = (Label) campos.get("erro");
            ButtonType salvar = (ButtonType) campos.get("salvar");
            ButtonType cancelar = (ButtonType) campos.get("cancelar");

            exibir(linhaCategoria, entrada);
            if (entrada) {
                categoria.getItems().setAll(categorias);
                ajuda.setText("Selecione a categoria e informe a quantidade recebida.");
            } else {
                ajuda.setText("Saldo disponível: " + numeros.format(saldoGeral())
                        + " peças. O registro conta como 1 atendimento.");
            }

            String titulo = entrada ? "Registrar entrada" : "Registrar saída";
            Alert alerta = new Alert(Alert.AlertType.NONE);
            alerta.initOwner(rolagem.getScene().getWindow());
            alerta.setTitle(titulo);
            alerta.setDialogPane(painel);
            BotoesDialogo.manterOrdemDeclarada(painel);
            alerta.setHeaderText(titulo);

            Node botaoSalvar = painel.lookupButton(salvar);
            botaoSalvar.getStyleClass().addAll("acao-doacao", "primaria");
            painel.lookupButton(cancelar).getStyleClass().add("acao-doacao");
            botaoSalvar.addEventFilter(ActionEvent.ACTION, evento -> {
                if (!salvarRegistro(entrada, categoria.getValue(), quantidade, erro)) {
                    evento.consume();
                }
            });

            alerta.setOnShown(evento ->
                    Platform.runLater((entrada ? categoria : quantidade)::requestFocus));

            if (alerta.showAndWait().orElse(cancelar) == salvar) {
                String sucesso = entrada ? "Entrada registrada."
                        : "Saída registrada. Um atendimento contabilizado.";
                if (atualizarDados()) {
                    atualizarResumoDaPrevia();
                    mensagem(aviso, sucesso);
                } else {
                    mensagem(aviso, sucesso + " A atualização dos totais falhou.");
                }
                rolagem.setVvalue(0);
            }
        } catch (IOException e) {
            e.printStackTrace();
            mensagem(aviso, "Não foi possível abrir a caixa de registro.");
        }
    }

    private boolean salvarRegistro(boolean entrada, String categoria, TextField quantidade, Label erro) {
        try {
            int itens = Integer.parseInt(quantidade.getText().strip());
            if (itens <= 0) {
                throw new NumberFormatException();
            }
            LocalDate hoje = LocalDate.now();
            Doacao doacao = entrada
                    ? new Doacao("ENTRADA", categoria, itens, hoje)
                    : new Doacao("SAIDA", itens, hoje);
            dao.salvar(doacao, responsavelId);
            return true;
        } catch (NumberFormatException e) {
            mensagem(erro, "Informe uma quantidade inteira maior que zero.");
            quantidade.requestFocus();
        } catch (IllegalArgumentException e) {
            mensagem(erro, e.getMessage());
        } catch (IllegalStateException e) {
            falha(erro, e);
        }
        return false;
    }

    void abrirRelatorio() {
        YearMonth atual = YearMonth.now();
        mesRelatorio.getSelectionModel().select(atual.getMonthValue() - 1);
        anoRelatorio.setValue(atual.getYear());
        abaRelatorio.getTabPane().getSelectionModel().select(abaRelatorio);
        gerarRelatorio();
    }

    @FXML
    private void gerarRelatorio() {
        Integer ano = anoRelatorio.getValue();
        int mes = mesRelatorio.getSelectionModel().getSelectedIndex() + 1;
        if (ano == null || mes == 0) {
            mensagem(avisoRelatorio, "Selecione o mês e o ano do relatório.");
            return;
        }

        YearMonth periodo = YearMonth.of(ano, mes);
        boolean editado = temAnotacoesEditadas();
        boolean mesmoPeriodo = periodo.equals(periodoDaPrevia);
        if (editado && !mesmoPeriodo && !confirmarTrocaDePeriodo()) {
            mesRelatorio.getSelectionModel().select(periodoDaPrevia.getMonthValue() - 1);
            anoRelatorio.setValue(periodoDaPrevia.getYear());
            return;
        }
        if (!atualizarDados()) {
            mensagem(avisoRelatorio, "Não foi possível atualizar os dados do relatório.");
            return;
        }

        try {
            if (!mesmoPeriodo || !editado) {
                Anotacoes anotacoes = dao.lerAnotacoes(periodo);
                anotacoesSalvas = anotacoes;
                observacoesEntradas.setText(anotacoes.entradas());
                observacoesAcoes.setText(anotacoes.acoesExternas());
            }
            periodoDaPrevia = periodo;
            tituloRelatorio.setText("Prévia de " + PERIODO.format(periodo));
            atualizarResumoDaPrevia();
            mensagem(avisoRelatorio, "");
            mensagem(aviso, "");
            exibir(previa, true);
            atualizarEstadoAnotacoes();
        } catch (IllegalStateException e) {
            falha(avisoRelatorio, e);
        }
    }

    @FXML
    private void salvarAnotacoes() {
        if (periodoDaPrevia == null) {
            return;
        }
        try {
            Anotacoes novas = anotacoesDaTela();
            dao.salvarAnotacoes(periodoDaPrevia, novas);
            anotacoesSalvas = novas;
            estadoAnotacoes.setText("Anotações salvas para " + PERIODO.format(periodoDaPrevia) + ".");
        } catch (IllegalStateException e) {
            e.printStackTrace();
            estadoAnotacoes.setText(e.getMessage());
        }
    }

    @FXML
    private void gerarPdf() {
        if (periodoDaPrevia == null) {
            return;
        }
        var anotacoes = anotacoesDaTela();
        var relatorio = new PdfRelatorioDoacoes.RelatorioMensal(periodoDaPrevia,
                entradasPorCategoria(periodoDaPrevia), saidasPorDia(periodoDaPrevia), saldoGeral(),
                notaParaPdf(anotacoes.entradas()), notaParaPdf(anotacoes.acoesExternas()));
        try {
            String resultado = PdfRelatorioDoacoes.gerar(rolagem.getScene().getWindow(), relatorio);
            if (resultado != null) {
                estadoAnotacoes.setText(resultado);
            }
        } catch (IllegalStateException e) {
            e.printStackTrace();
            estadoAnotacoes.setText(e.getMessage());
        }
    }

    private boolean confirmarTrocaDePeriodo() {
        var trocar = new ButtonType("Trocar período", ButtonBar.ButtonData.OK_DONE);
        var alerta = new Alert(Alert.AlertType.CONFIRMATION,
                "Existem anotações sem salvar na prévia anterior. Deseja trocar o período mesmo assim?",
                ButtonType.CANCEL, trocar);
        alerta.initOwner(rolagem.getScene().getWindow());
        alerta.setHeaderText("Anotações ainda sem salvar");
        BotoesDialogo.manterOrdemDeclarada(alerta.getDialogPane());
        return alerta.showAndWait().orElse(ButtonType.CANCEL) == trocar;
    }

    private Map<String, Long> entradasPorCategoria(YearMonth periodo) {
        var totais = new LinkedHashMap<String, Long>();
        categorias.forEach(nome -> totais.put(nome, 0L));
        for (var movimento : movimentos) {
            Doacao doacao = movimento.doacao();
            if (ehEntrada(movimento) && periodo.equals(YearMonth.from(doacao.getData()))) {
                String nome = doacao.getCategoria() == null ? "Sem categoria" : doacao.getCategoria();
                totais.merge(nome, (long) doacao.getQuantidade(), Long::sum);
            }
        }
        return totais;
    }

    private void atualizarResumoDaPrevia() {
        if (periodoDaPrevia != null) {
            resumoEntradas.setText(textoEntradas(periodoDaPrevia));
            resumoSaidas.setText(textoSaidas(periodoDaPrevia));
            resumoSaldo.setText("Estoque geral atual: " + numeros.format(saldoGeral()) + " peças");
        }
    }

    private String textoEntradas(YearMonth periodo) {
        var texto = new StringBuilder();
        entradasPorCategoria(periodo).forEach((nome, valor) ->
                texto.append(nome).append(" · ").append(numeros.format(valor)).append(" peças\n"));
        return texto.append("Total recebido: ").append(numeros.format(somarPecas(periodo, true)))
                .append(" peças").toString();
    }

    private List<PdfRelatorioDoacoes.SaidaDia> saidasPorDia(YearMonth periodo) {
        var porDia = new TreeMap<LocalDate, List<Doacao>>();
        for (var movimento : movimentos) {
            Doacao doacao = movimento.doacao();
            if (!ehEntrada(movimento) && periodo.equals(YearMonth.from(doacao.getData()))) {
                porDia.computeIfAbsent(doacao.getData(), data -> new ArrayList<>()).add(doacao);
            }
        }
        return porDia.entrySet().stream().map(dia -> new PdfRelatorioDoacoes.SaidaDia(
                dia.getKey(), dia.getValue().stream().mapToLong(Doacao::getQuantidade).sum(),
                dia.getValue().size())).toList();
    }

    private String textoSaidas(YearMonth periodo) {
        var saidas = saidasPorDia(periodo);
        var texto = new StringBuilder();
        long pecas = 0;
        int atendimentos = 0;
        for (var dia : saidas) {
            pecas += dia.pecas();
            atendimentos += dia.atendimentos();
            texto.append(DATA.format(dia.data())).append(" · ").append(numeros.format(dia.pecas()))
                    .append(" peças repassadas · ").append(numeros.format(dia.atendimentos()))
                    .append(dia.atendimentos() == 1 ? " atendimento\n" : " atendimentos\n");
        }
        if (saidas.isEmpty()) {
            texto.append("Nenhuma saída registrada no mês.\n");
        }
        return texto.append("Total repassado: ").append(numeros.format(pecas)).append(" peças\n")
                .append("Total de atendimentos: ").append(numeros.format(atendimentos)).toString();
    }
    private long somarPecas(YearMonth periodo, boolean entrada) {
        return movimentos.stream()
                .filter(m -> ehEntrada(m) == entrada && periodo.equals(YearMonth.from(m.doacao().getData())))
                .mapToLong(m -> m.doacao().getQuantidade()).sum();
    }

    private long saldoGeral() {
        return movimentos.stream()
                .mapToLong(m -> ehEntrada(m) ? m.doacao().getQuantidade() : -(long) m.doacao().getQuantidade())
                .sum();
    }

    private static boolean ehEntrada(Movimento movimento) {
        return "ENTRADA".equals(movimento.doacao().getTipo());
    }

    private static String tipoExibido(Movimento movimento) {
        return ehEntrada(movimento) ? ENTRADA : SAIDA;
    }

    private static String normalizar(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}+", "").toLowerCase(PT);
    }

    private Anotacoes anotacoesDaTela() {
        return new Anotacoes(observacoesEntradas.getText(), observacoesAcoes.getText());
    }

    private boolean temAnotacoesEditadas() {
        return periodoDaPrevia != null && !anotacoesSalvas.equals(anotacoesDaTela());
    }

    private void atualizarEstadoAnotacoes() {
        estadoAnotacoes.setText(temAnotacoesEditadas()
                ? "Há alterações nas anotações para salvar."
                : "Você pode atualizar e salvar as anotações durante o mês.");
    }

    private static String notaParaPdf(String texto) {
        return texto.isBlank() ? "Sem observações." : texto;
    }

    private static void exibir(Node elemento, boolean exibir) {
        elemento.setVisible(exibir);
        elemento.setManaged(exibir);
    }

    private static void mensagem(Label campo, String texto) {
        campo.setText(texto);
        exibir(campo, !texto.isEmpty());
    }

    private static void falha(Label campo, IllegalStateException erro) {
        erro.printStackTrace();
        mensagem(campo, erro.getMessage());
    }
}
