package controller;

import java.time.LocalDate;
import java.time.Month;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;

import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import model.Doacao;
import model.Emprestimo;
import model.dao.DoacaoDAO;

public class EstatisticasController {

    private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/uuuu");

    public record TotaisMes(Month mes, long recebidas, long repassadas, long atendimentos) {}

    private final DoacaoDAO doacaoDAO = new DoacaoDAO();
    private final FiltraEstatisticas estatisticas = new FiltraEstatisticas();
    private final NumberFormat numeros = NumberFormat.getIntegerInstance(PT_BR);

    @FXML private ScrollPane rolagem;
    @FXML private TabPane abas;
    @FXML private Tab abaAcompanhamento;
    @FXML private HBox filtroAno;
    @FXML private ComboBox<Integer> comboAno;
    @FXML private Button btnExportar;
    @FXML private Label aviso;
    @FXML private Label lblRecebidas, lblRepassadas, lblSaldo, lblResumo;
    @FXML private Label lblTituloAtendimentos, lblTotalAtendimentos, lblTotalPessoas;
    @FXML private BarChart<String, Number> graficoDoacoes;
    @FXML private VBox listaBarras;
    @FXML private TableView<TotaisMes> tabelaDoacoes;
    @FXML private TableColumn<TotaisMes, String> colMes;
    @FXML private TableColumn<TotaisMes, Long> colRecebidas, colRepassadas;
    @FXML private TableView<Emprestimo> tabelaAcompanhamento;
    @FXML private TableColumn<Emprestimo, String> colBeneficiario, colItem, colRetirada, colContato;
    @FXML private TableColumn<Emprestimo, Long> colDias;

    private List<Doacao> doacoes = List.of();
    private List<TotaisMes> meses = List.of();
    private List<Emprestimo> acompanhamento = List.of();
    private boolean doacoesCarregadas;

    @FXML
    private void initialize() {
        tabelaDoacoes.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        colMes.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(nomeMes(c.getValue().mes(), TextStyle.FULL)));
        colRecebidas.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().recebidas()));
        colRepassadas.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().repassadas()));

        tabelaAcompanhamento.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        colBeneficiario.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().getNome()));
        colItem.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().getCategoria()));
        colRetirada.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(DATA.format(c.getValue().getData())));
        colRetirada.setSortable(false);
        colDias.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(diasEmAberto(c.getValue())));
        colContato.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(contato(c.getValue())));

        for (Tab aba : abas.getTabs()) {
            aba.getContent().managedProperty().bind(aba.selectedProperty());
        }
        abas.getSelectionModel().selectedItemProperty().addListener((obs, anterior, atual) -> {
            mostrar(filtroAno, atual != abaAcompanhamento);
            if (rolagem.getScene() != null && rolagem.isVisible()) {
                atualizarAba();
            }
            rolagem.setVvalue(0);
        });
        comboAno.valueProperty().addListener((obs, anterior, atual) -> {
            if (atual != null && doacoesCarregadas) {
                preencherAno(atual);
            }
        });
    }

    void abrir() {
        doacoesCarregadas = false;
        rolagem.setVvalue(0);
        atualizarAba();
    }

    private void atualizarAba() {
        mostrar(aviso, false);
        btnExportar.setDisable(true);

        try {
            if (acompanhamentoSelecionado()) {
                carregarAcompanhamento();
            } else if (!doacoesCarregadas) {
                carregarDoacoes();
            }
            btnExportar.setDisable(false);
        } catch (IllegalStateException e) {
            e.printStackTrace();
            aviso.setText("Não foi possível carregar as estatísticas. Confira a conexão com o banco.");
            mostrar(aviso, true);
        }
    }

    private void carregarDoacoes() {
        doacoes = doacaoDAO.listarTodas();
        var anos = new TreeSet<Integer>(Comparator.reverseOrder());
        int anoAtual = LocalDate.now().getYear();
        anos.add(anoAtual);
        for (Doacao doacao : doacoes) {
            anos.add(doacao.getData().getYear());
        }

        Integer selecao = comboAno.getValue();
        int ano = selecao != null && anos.contains(selecao) ? selecao : anoAtual;
        comboAno.getItems().setAll(anos);
        comboAno.setValue(ano);
        doacoesCarregadas = true;
        preencherAno(ano);
    }

    private void preencherAno(int ano) {
        meses = calcularMeses(doacoes, ano);
        long recebidas = meses.stream().mapToLong(TotaisMes::recebidas).sum();
        long repassadas = meses.stream().mapToLong(TotaisMes::repassadas).sum();
        long atendimentos = meses.stream().mapToLong(TotaisMes::atendimentos).sum();

        lblRecebidas.setText(numeros.format(recebidas));
        lblRepassadas.setText(numeros.format(repassadas));
        lblSaldo.setText(numeros.format(recebidas - repassadas));
        lblResumo.setText(recebidas == 0 && repassadas == 0
                ? "Sem doações registradas para " + ano + "."
                : "Selecione o cabeçalho Recebidas ou Repassadas na tabela para ordenar os valores.");

        var entradas = new XYChart.Series<String, Number>();
        entradas.setName("Recebidas");
        var saidas = new XYChart.Series<String, Number>();
        saidas.setName("Repassadas");
        long maiorMes = Math.max(1, meses.stream().mapToLong(TotaisMes::atendimentos).max().orElse(0));

        listaBarras.getChildren().clear();
        for (TotaisMes mes : meses) {
            String abreviacao = nomeMes(mes.mes(), TextStyle.SHORT);
            entradas.getData().add(new XYChart.Data<>(abreviacao, mes.recebidas()));
            saidas.getData().add(new XYChart.Data<>(abreviacao, mes.repassadas()));
            listaBarras.getChildren().add(barraAtendimentos(mes, maiorMes));
        }
        graficoDoacoes.getData().setAll(List.of(entradas, saidas));
        tabelaDoacoes.getItems().setAll(meses);
        tabelaDoacoes.sort();

        lblTituloAtendimentos.setText("Atendimentos realizados em " + ano);
        lblTotalAtendimentos.setText(numeros.format(atendimentos));
    }

    static List<TotaisMes> calcularMeses(List<Doacao> doacoes, int ano) {
        long[] recebidas = new long[12];
        long[] repassadas = new long[12];
        long[] atendimentos = new long[12];
        for (Doacao doacao : doacoes) {
            if (doacao.getData().getYear() != ano) {
                continue;
            }
            int mes = doacao.getData().getMonthValue() - 1;
            if ("ENTRADA".equalsIgnoreCase(doacao.getTipo())) {
                recebidas[mes] += doacao.getQuantidade();
            } else if ("SAIDA".equalsIgnoreCase(doacao.getTipo())) {
                repassadas[mes] += doacao.getQuantidade();
                atendimentos[mes]++;
            }
        }

        List<TotaisMes> meses = new ArrayList<>(12);
        for (Month mes : Month.values()) {
            int indice = mes.getValue() - 1;
            meses.add(new TotaisMes(mes, recebidas[indice], repassadas[indice], atendimentos[indice]));
        }
        return meses;
    }

    private HBox barraAtendimentos(TotaisMes mes, long maiorMes) {
        String nome = nomeMes(mes.mes(), TextStyle.FULL);
        var rotuloMes = new Label(nome);
        rotuloMes.setMinWidth(90);
        var barra = new ProgressBar((double) mes.atendimentos() / maiorMes);
        barra.setMaxWidth(Double.MAX_VALUE);
        barra.setAccessibleText(nome + ": " + numeros.format(mes.atendimentos()) + " atendimentos");
        barra.getStyleClass().add("stat-progress");
        HBox.setHgrow(barra, Priority.ALWAYS);
        var valor = new Label(numeros.format(mes.atendimentos()));
        valor.setMinWidth(45);
        valor.setAlignment(Pos.CENTER_RIGHT);
        valor.getStyleClass().add("bar-value");
        var linha = new HBox(14, rotuloMes, barra, valor);
        linha.setAlignment(Pos.CENTER_LEFT);
        return linha;
    }

    private void carregarAcompanhamento() {
        acompanhamento = estatisticas.listarEmprestimosParaAcompanhamento().stream()
                .sorted(Comparator.comparing(Emprestimo::getData))
                .toList();
        tabelaAcompanhamento.getItems().setAll(acompanhamento);
        tabelaAcompanhamento.sort();

        long pessoas = acompanhamento.stream().map(e -> e.getBeneficiario().getId()).distinct().count();
        lblTotalPessoas.setText(numeros.format(pessoas) + (pessoas == 1 ? " pessoa" : " pessoas"));
    }

    @FXML
    private void exportarRelatorio() {
        mostrar(aviso, false);
        try {
            String resultado;
            if (acompanhamentoSelecionado()) {
                resultado = PdfRelatorioDoacoes.gerar(rolagem.getScene().getWindow(),
                        "emprestimos-acompanhamento-" + LocalDate.now() + ".pdf", relatorioAcompanhamento());
            } else {
                int ano = comboAno.getValue();
                boolean atendimento = abas.getSelectionModel().getSelectedIndex() == 1;
                String nome = (atendimento ? "atendimentos-" : "estatisticas-doacoes-") + ano + ".pdf";
                resultado = PdfRelatorioDoacoes.gerar(rolagem.getScene().getWindow(), nome,
                        relatorioAnual(ano, atendimento));
            }
            if (resultado != null) {
                aviso.setText(resultado);
                mostrar(aviso, true);
            }
        } catch (IllegalStateException e) {
            aviso.setText(e.getMessage());
            mostrar(aviso, true);
        }
    }

    private String relatorioAnual(int ano, boolean atendimento) {
        var texto = new StringBuilder("Loja Solidária Irmã Dulce\nEstatísticas de ");
        texto.append(atendimento ? "atendimentos" : "doações").append(" — ").append(ano).append("\n\n");
        if (atendimento) {
            texto.append("Total de atendimentos: ").append(lblTotalAtendimentos.getText()).append("\n\n");
        } else {
            texto.append("Total recebido: ").append(lblRecebidas.getText()).append(" peças\n")
                 .append("Total repassado: ").append(lblRepassadas.getText()).append(" peças\n")
                 .append("Saldo do período: ").append(lblSaldo.getText()).append(" peças\n\n");
        }
        for (TotaisMes mes : meses) {
            texto.append(nomeMes(mes.mes(), TextStyle.FULL)).append(" · ");
            if (atendimento) {
                texto.append(numeros.format(mes.atendimentos())).append(" atendimentos");
            } else {
                texto.append(numeros.format(mes.recebidas())).append(" recebidas · ")
                     .append(numeros.format(mes.repassadas())).append(" repassadas");
            }
            texto.append('\n');
        }
        return texto.toString();
    }

    private String relatorioAcompanhamento() {
        var texto = new StringBuilder("Loja Solidária Irmã Dulce\nEmpréstimos ativos há mais de 7 dias\n\n");
        texto.append("Consulta de ").append(DATA.format(LocalDate.now())).append(" · ")
             .append(lblTotalPessoas.getText()).append("\n\n");
        for (Emprestimo emprestimo : acompanhamento) {
            texto.append(emprestimo.getNome()).append(" · ").append(emprestimo.getCategoria()).append('\n')
                 .append("Retirada em ").append(DATA.format(emprestimo.getData())).append(" · ")
                 .append(diasEmAberto(emprestimo)).append(" dias em aberto\n\n");
        }
        if (acompanhamento.isEmpty()) {
            texto.append("Nenhum empréstimo precisa de acompanhamento.\n");
        }
        return texto.toString();
    }

    private boolean acompanhamentoSelecionado() {
        return abas.getSelectionModel().getSelectedItem() == abaAcompanhamento;
    }

    private static long diasEmAberto(Emprestimo emprestimo) {
        return ChronoUnit.DAYS.between(emprestimo.getData(), LocalDate.now());
    }

    private static String contato(Emprestimo emprestimo) {
        String telefone = emprestimo.getTelefone();
        return telefone == null || telefone.isBlank() ? "—" : telefone;
    }

    private static String nomeMes(Month mes, TextStyle estilo) {
        String nome = mes.getDisplayName(estilo, PT_BR);
        return Character.toUpperCase(nome.charAt(0)) + nome.substring(1);
    }

    private static void mostrar(Node node, boolean mostrar) {
        node.setVisible(mostrar);
        node.setManaged(mostrar);
    }
}
