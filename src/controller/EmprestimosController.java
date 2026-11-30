package controller;

import java.io.IOException;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import model.Beneficiario;
import model.Emprestimo;
import model.dao.BeneficiarioDAO;
import model.dao.EmprestimoDAO;

public class EmprestimosController {

    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/uuuu");

    // Ajuste se os FXML dos diálogos ficarem em outra pasta (ao lado da pasta style).
    private static final String FXML_CADASTRO_PESSOA = "/view/cadastro-pessoa.fxml";
    private static final String FXML_NOVO_EMPRESTIMO = "/view/registro-emprestimo.fxml";

    private enum Formulario { ESTOQUE }

    private enum Situacao {
        TODAS("Todas"),
        ATE_TRES("Até 3 dias"),
        QUATRO_A_SETE("De 4 a 7 dias"),
        MAIS_DE_SETE("Mais de 7 dias");

        private final String descricao;

        Situacao(String descricao) {
            this.descricao = descricao;
        }

        @Override
        public String toString() {
            return descricao;
        }
    }

    // Campos dos diálogos (injetados pelo FXMLLoader a partir dos fx:id dos FXML).
    private static final class FormPessoa {
        @FXML private TextField nome, cpf, telefone;
        @FXML private Label erro;
        @FXML private ButtonType salvar;
    }

    private static final class FormEmprestimo {
        @FXML private TextField cpf, quantidade;
        @FXML private ComboBox<String> item;
        @FXML private Label saldo, erro;
        @FXML private ButtonType salvar;
    }

    @FXML private ScrollPane rolagemEmprestimos;
    @FXML private Label aviso;
    @FXML private Label tituloFormulario;
    @FXML private Label erroFormulario;
    @FXML private Label saldoEstoque;

    @FXML private VBox formulario;
    @FXML private FlowPane formEstoque;

    @FXML private ComboBox<String> itemEstoque;
    @FXML private TextField quantidadeEstoque;

    @FXML private Label totalAtivos;
    @FXML private Label totalProximos;
    @FXML private Label totalMaisSete;
    @FXML private TextField campoBusca;
    @FXML private ComboBox<Situacao> filtroSituacao;
    @FXML private TableView<Emprestimo> tabelaEmprestimos;
    @FXML private TableColumn<Emprestimo, String> colunaBeneficiario;
    @FXML private TableColumn<Emprestimo, String> colunaItem;
    @FXML private TableColumn<Emprestimo, LocalDate> colunaRetirada;
    @FXML private TableColumn<Emprestimo, Long> colunaTempo;
    @FXML private TableColumn<Emprestimo, Situacao> colunaSituacao;
    @FXML private TableColumn<Emprestimo, Emprestimo> colunaAcao;

    private final EmprestimoDAO emprestimos = new EmprestimoDAO();
    private final BeneficiarioDAO beneficiarios = new BeneficiarioDAO();
    private List<Emprestimo> ativos = List.of();
    private Map<String, Integer> estoque = Map.of();
    private Formulario formularioAtual;

    @FXML
    private void initialize() {
        tabelaEmprestimos.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        tabelaEmprestimos.setPlaceholder(new Label("Nenhum empréstimo ativo para os filtros escolhidos."));
        filtroSituacao.getItems().setAll(Situacao.values());
        filtroSituacao.setValue(Situacao.TODAS);
        campoBusca.textProperty().addListener((obs, antigo, atual) -> filtrarEmprestimos());
        filtroSituacao.valueProperty().addListener((obs, antigo, atual) -> filtrarEmprestimos());
        itemEstoque.getEditor().textProperty().addListener((obs, antigo, atual) -> atualizarSaldoEstoque());

        colunaBeneficiario.setCellValueFactory(c -> {
            Emprestimo emprestimo = c.getValue();
            String cpf = emprestimo.getCpf();
            String finalCpf = cpf == null || cpf.length() < 4 ? "" : " · CPF final " + cpf.substring(cpf.length() - 4);
            return new ReadOnlyObjectWrapper<>(emprestimo.getNome() + finalCpf);
        });
        colunaItem.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(
                c.getValue().getCategoria() + " · " + c.getValue().getQuantidade()));
        colunaRetirada.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().getData()));
        colunaTempo.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(diasEmAberto(c.getValue())));
        colunaSituacao.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(situacao(c.getValue())));
        colunaAcao.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue()));

        colunaRetirada.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(LocalDate data, boolean vazio) {
                super.updateItem(data, vazio);
                setText(vazio || data == null ? null : DATA.format(data));
            }
        });
        colunaTempo.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(Long dias, boolean vazio) {
                super.updateItem(dias, vazio);
                setText(vazio || dias == null ? null : dias + (dias == 1 ? " dia" : " dias"));
            }
        });
        colunaAcao.setCellFactory(c -> new TableCell<>() {
            private final Button devolver = new Button("Registrar devolução");
            {
                devolver.getStyleClass().add("secondary-button");
                devolver.setOnAction(evento -> confirmarDevolucao(getItem()));
            }

            @Override
            protected void updateItem(Emprestimo emprestimo, boolean vazio) {
                super.updateItem(emprestimo, vazio);
                setGraphic(vazio || emprestimo == null ? null : devolver);
                if (!vazio && emprestimo != null) {
                    devolver.setAccessibleText("Registrar devolução de " + emprestimo.getNome());
                }
            }
        });
    }

    boolean abrir() {
        cancelarFormulario();
        mensagem(aviso, "");
        rolagemEmprestimos.setVvalue(0);
        try {
            atualizarDados();
            return true;
        } catch (IllegalStateException e) {
            mensagem(aviso, e.getMessage());
            return false;
        }
    }

    @FXML
    private void abrirCadastroPessoa() {
        FormPessoa f = new FormPessoa();
        DialogPane painel = carregar(FXML_CADASTRO_PESSOA, f);
        mostrarDialogo(painel, f.salvar, f.erro,
                () -> salvarPessoa(f.nome.getText().strip(), f.cpf.getText(), f.telefone.getText().strip()));
    }

    @FXML
    void abrirNovoEmprestimo() {
        FormEmprestimo f = new FormEmprestimo();
        DialogPane painel = carregar(FXML_NOVO_EMPRESTIMO, f);
        f.item.getItems().setAll(estoque.keySet());
        f.item.valueProperty().addListener((obs, antigo, atual) ->
                f.saldo.setText("Quantidade disponível: " + estoque.getOrDefault(atual, 0)));
        mostrarDialogo(painel, f.salvar, f.erro,
                () -> salvarEmprestimo(f.cpf.getText(), f.item.getValue(), f.quantidade.getText()));
    }

    @FXML
    private void abrirEstoque() {
        itemEstoque.setValue(null);
        itemEstoque.getEditor().clear();
        quantidadeEstoque.clear();
        atualizarSaldoEstoque();
        abrirFormulario(Formulario.ESTOQUE, "Adicionar ao estoque de empréstimos", itemEstoque);
    }

    private DialogPane carregar(String recurso, Object controle) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource(recurso));
            loader.setController(controle);
            return loader.load();
        } catch (IOException e) {
            throw new IllegalStateException("Não foi possível abrir o formulário.", e);
        }
    }

    // Mantém o diálogo aberto e mostra o erro dentro dele quando a validação falha.
    private void mostrarDialogo(DialogPane painel, ButtonType salvar, Label erro, Supplier<String> acao) {
        Dialog<ButtonType> dialogo = new Dialog<>();
        dialogo.setDialogPane(painel);
        dialogo.initOwner(rolagemEmprestimos.getScene().getWindow());
        String[] sucesso = new String[1];
        painel.lookupButton(salvar).addEventFilter(ActionEvent.ACTION, evento -> {
            try {
                sucesso[0] = acao.get();
            } catch (IllegalArgumentException | IllegalStateException e) {
                erro.setText(e.getMessage());
                evento.consume();
            }
        });
        dialogo.showAndWait();
        if (sucesso[0] != null) {
            concluir(sucesso[0]);
        }
    }

    private void abrirFormulario(Formulario tela, String titulo, Node foco) {
        formularioAtual = tela;
        tituloFormulario.setText(titulo);
        mensagem(aviso, "");
        mensagem(erroFormulario, "");
        exibir(formEstoque, tela == Formulario.ESTOQUE);
        exibir(formulario, true);
        rolagemEmprestimos.setVvalue(0);
        foco.requestFocus();
    }

    @FXML
    private void cancelarFormulario() {
        formularioAtual = null;
        exibir(formulario, false);
        mensagem(erroFormulario, "");
    }

    @FXML
    private void salvarFormulario() {
        if (formularioAtual == null) {
            return;
        }

        String sucesso;
        try {
            sucesso = switch (formularioAtual) {
                case ESTOQUE -> salvarEstoque();
            };
        } catch (IllegalArgumentException | IllegalStateException e) {
            mensagem(erroFormulario, e.getMessage());
            return;
        }

        cancelarFormulario();
        concluir(sucesso);
    }

    private String salvarPessoa(String nome, String cpfTexto, String telefone) {
        String cpf = cpfValido(cpfTexto);

        if (nome.isEmpty() || nome.length() > 150) {
            throw new IllegalArgumentException("Informe o nome do beneficiário, com até 150 caracteres.");
        }
        if (telefone.length() > 20) {
            throw new IllegalArgumentException("Informe um telefone com até 20 caracteres.");
        }
        if (beneficiarios.buscarPorCpf(cpf) != null) {
            throw new IllegalArgumentException("Já existe um beneficiário com este CPF.");
        }

        Beneficiario pessoa = new Beneficiario();
        pessoa.setNome(nome);
        pessoa.setCpf(cpf);
        pessoa.setTelefone(telefone.isEmpty() ? null : telefone);
        beneficiarios.salvarBeneficiario(pessoa);
        if (pessoa.getId() <= 0) {
            throw new IllegalStateException(
                    "Não foi possível confirmar o cadastro. Verifique se o CPF já foi registrado.");
        }
        return "Beneficiário cadastrado.";
    }

    private String salvarEmprestimo(String cpfTexto, String item, String quantidadeTexto) {
        String cpf = cpfValido(cpfTexto);
        int quantidade = quantidadePositiva(quantidadeTexto);
        if (item == null) {
            throw new IllegalArgumentException("Selecione o item do empréstimo.");
        }

        Beneficiario pessoa = beneficiarios.buscarPorCpf(cpf);
        if (pessoa == null) {
            throw new IllegalArgumentException("Beneficiário não encontrado. Confira o CPF ou cadastre a pessoa.");
        }
        Emprestimo emprestimo = new Emprestimo(pessoa, true, LocalDate.now());
        emprestimo.setCategoria(item);
        emprestimo.setQuantidade(quantidade);
        emprestimos.registrarNovoEmprestimo(emprestimo);
        return "Empréstimo registrado.";
    }

    private String salvarEstoque() {
        String item = itemEstoque.getEditor().getText().strip();
        int quantidade = quantidadePositiva(quantidadeEstoque.getText());
        emprestimos.adicionarAoEstoque(item, quantidade);
        return "Estoque de empréstimos atualizado.";
    }

    private void confirmarDevolucao(Emprestimo emprestimo) {
        if (emprestimo == null) {
            return;
        }
        Alert confirmar = new Alert(Alert.AlertType.CONFIRMATION);
        confirmar.setTitle("Registrar devolução");
        confirmar.setHeaderText("Confirmar devolução");
        confirmar.setContentText(emprestimo.getNome() + "\n" + emprestimo.getCategoria()
                + " · Quantidade: " + emprestimo.getQuantidade());
        confirmar.getButtonTypes().setAll(ButtonType.OK, ButtonType.CANCEL);
        confirmar.initOwner(rolagemEmprestimos.getScene().getWindow());
        if (confirmar.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) {
            return;
        }
        rolagemEmprestimos.setVvalue(0);
        try {
            emprestimos.registrarDevolucao(emprestimo.getId());
            concluir("Devolução registrada. Estoque atualizado.");
        } catch (IllegalArgumentException | IllegalStateException e) {
            mensagem(aviso, e.getMessage());
        }
    }

    private void concluir(String sucesso) {
        try {
            atualizarDados();
            mensagem(aviso, sucesso);
        } catch (IllegalStateException e) {
            mensagem(aviso, sucesso + " " + e.getMessage());
        }
    }

    private void atualizarDados() {
        Map<String, Integer> estoqueAtual = emprestimos.lerEstoqueEmprestimos();
        List<Emprestimo> ativosAtuais = emprestimos.listarEmprestimos().stream()
                .filter(Emprestimo::estaEmprestado)
                .sorted(Comparator.comparing(Emprestimo::getData).reversed()
                        .thenComparing(Comparator.comparingInt(Emprestimo::getId).reversed()))
                .toList();

        estoque = estoqueAtual;
        ativos = ativosAtuais;
        itemEstoque.getItems().setAll(estoque.keySet());
        atualizarSaldoEstoque();
        totalAtivos.setText(Integer.toString(ativos.size()));
        totalProximos.setText(Long.toString(ativos.stream()
                .filter(emprestimo -> situacao(emprestimo) == Situacao.QUATRO_A_SETE).count()));
        totalMaisSete.setText(Long.toString(ativos.stream()
                .filter(emprestimo -> situacao(emprestimo) == Situacao.MAIS_DE_SETE).count()));
        filtrarEmprestimos();
    }

    private void filtrarEmprestimos() {
        String busca = normalizar(campoBusca.getText());
        String cpfBusca = limparCpf(campoBusca.getText());
        Situacao filtro = filtroSituacao.getValue();

        var filtrados = ativos.stream()
                .filter(emp -> filtro == null || filtro == Situacao.TODAS || situacao(emp) == filtro)
                .filter(emp -> normalizar(emp.getNome()).contains(busca)
                        || normalizar(emp.getCategoria()).contains(busca)
                        || (!cpfBusca.isEmpty() && cpfBusca.matches("\\d+")
                            && emp.getCpf() != null && emp.getCpf().contains(cpfBusca)))
                .toList();
        tabelaEmprestimos.getItems().setAll(filtrados);
        tabelaEmprestimos.sort();
    }

    private void atualizarSaldoEstoque() {
        String item = itemEstoque.getEditor().getText().strip();
        var saldo = estoque.entrySet().stream()
                .filter(par -> normalizar(par.getKey()).equals(normalizar(item)))
                .map(Map.Entry::getValue)
                .findFirst().orElse(0);
        saldoEstoque.setText(item.isEmpty() ? "Selecione um item para consultar o saldo." : "Saldo atual: " + saldo);
    }

    private static long diasEmAberto(Emprestimo emprestimo) {
        return Math.max(0, ChronoUnit.DAYS.between(emprestimo.getData(), LocalDate.now()));
    }

    private static Situacao situacao(Emprestimo emprestimo) {
        long dias = diasEmAberto(emprestimo);
        if (dias > 7) {
            return Situacao.MAIS_DE_SETE;
        }
        return dias >= 4 ? Situacao.QUATRO_A_SETE : Situacao.ATE_TRES;
    }

    private static String normalizar(String texto) {
        return Normalizer.normalize(texto.strip(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT);
    }

    private static String limparCpf(String cpf) {
        return cpf.replaceAll("[.\\s-]", "");
    }

    private static String cpfValido(String texto) {
        String cpf = limparCpf(texto);
        if (!cpf.matches("\\d{11}")) {
            throw new IllegalArgumentException("Informe um CPF com 11 dígitos.");
        }
        return cpf;
    }

    private static int quantidadePositiva(String texto) {
        try {
            int quantidade = Integer.parseInt(texto.strip());
            if (quantidade > 0) {
                return quantidade;
            }
        } catch (NumberFormatException e) {
            // A mensagem também atende valores vazios, negativos e fora do limite de int.
        }
        throw new IllegalArgumentException("Informe uma quantidade inteira maior que zero.");
    }

    private static void exibir(Node no, boolean exibir) {
        no.setVisible(exibir);
        no.setManaged(exibir);
    }

    private static void mensagem(Label destino, String texto) {
        destino.setText(texto);
        exibir(destino, !texto.isEmpty());
    }
}