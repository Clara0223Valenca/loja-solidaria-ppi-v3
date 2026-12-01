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

import javafx.application.Platform;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;
import model.Beneficiario;
import model.Emprestimo;
import model.dao.BeneficiarioDAO;
import model.dao.EmprestimoDAO;

public class EmprestimosController {

    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/uuuu");

    // Ajuste se os FXML dos diálogos ficarem em outra pasta (ao lado da pasta style).
    private static final String FXML_CADASTRO_PESSOA = "/view/cadastro-pessoa.fxml";
    private static final String FXML_NOVO_EMPRESTIMO = "/view/registro-emprestimo.fxml";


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
        @FXML private CheckBox cpfNaoInformado;
        @FXML private Label erro;
        @FXML private ButtonType salvar;
    }

    private static final class FormEmprestimo {
        @FXML private TextField buscaPessoa, quantidade;
        @FXML private ComboBox<Beneficiario> pessoa;
        @FXML private ComboBox<String> item;
        @FXML private Label saldo, erro;
        @FXML private ButtonType salvar;
    }

    @FXML private ScrollPane rolagemEmprestimos;
    @FXML private Label aviso;
    @FXML private Label erroFormulario;
    @FXML private Label saldoEstoque;

    @FXML private VBox formulario;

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

    @FXML private TabPane abasEmprestimos;
    @FXML private Tab abaPessoas;
    @FXML private TextField campoBuscaPessoa;
    @FXML private TableView<Beneficiario> tabelaPessoas;
    @FXML private TableColumn<Beneficiario, Integer> colunaCadastro;
    @FXML private TableColumn<Beneficiario, String> colunaNomePessoa, colunaCpfPessoa, colunaTelefonePessoa;
    @FXML private Label totalPessoas;

    private final EmprestimoDAO emprestimos = new EmprestimoDAO();
    private final BeneficiarioDAO beneficiarios = new BeneficiarioDAO();
    private List<Emprestimo> ativos = List.of();
    private List<Beneficiario> pessoas = List.of();
    private Map<String, Integer> estoque = Map.of();

    @FXML
    private void initialize() {
        tabelaPessoas.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        tabelaPessoas.setPlaceholder(new Label("Nenhuma pessoa encontrada."));
        colunaCadastro.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().getId()));
        colunaNomePessoa.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().getNome()));
        colunaCpfPessoa.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(cpfParaExibir(c.getValue())));
        colunaTelefonePessoa.setCellValueFactory(c -> {
            String telefone = c.getValue().getTelefone();
            return new ReadOnlyObjectWrapper<>(telefone == null || telefone.isBlank() ? "Não informado" : telefone);
        });
        campoBuscaPessoa.textProperty().addListener((obs, anterior, atual) -> filtrarPessoas());

        abasEmprestimos.getTabs().forEach(aba ->
                aba.getContent().managedProperty().bind(aba.selectedProperty()));
        abasEmprestimos.getSelectionModel().selectedItemProperty().addListener((obs, anterior, atual) -> {
            cancelarFormulario();
            mensagem(aviso, "");
            rolagemEmprestimos.setVvalue(0);
            if (atual == abaPessoas) {
                try {
                    atualizarPessoas();
                } catch (IllegalStateException e) {
                    mensagem(aviso, e.getMessage());
                }
            }
        });

        tabelaEmprestimos.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        tabelaEmprestimos.setPlaceholder(new Label("Nenhum empréstimo ativo para os filtros escolhidos."));
        tabelaEmprestimos.setOnKeyPressed(evento -> {
            Emprestimo selecionado = tabelaEmprestimos.getSelectionModel().getSelectedItem();
            if (evento.getCode() == KeyCode.ENTER && selecionado != null) {
                evento.consume();
                confirmarDevolucao(selecionado);
            }
        });
        filtroSituacao.getItems().setAll(Situacao.values());
        filtroSituacao.setValue(Situacao.TODAS);
        campoBusca.textProperty().addListener((obs, antigo, atual) -> filtrarEmprestimos());
        filtroSituacao.valueProperty().addListener((obs, antigo, atual) -> filtrarEmprestimos());
        itemEstoque.getEditor().textProperty().addListener((obs, antigo, atual) -> atualizarSaldoEstoque());

        colunaBeneficiario.setCellValueFactory(c ->
                new ReadOnlyObjectWrapper<>(identificarPessoa(c.getValue().getBeneficiario())));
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
            if (abaPessoas.isSelected()) {
                atualizarPessoas();
            }
            return true;
        } catch (IllegalStateException e) {
            mensagem(aviso, e.getMessage());
            return false;
        }
    }

    @FXML
    private void abrirCadastroPessoa() {
        FormPessoa f = new FormPessoa();
        try {
            DialogPane painel = carregar(FXML_CADASTRO_PESSOA, f);
            f.cpf.disableProperty().bind(f.cpfNaoInformado.selectedProperty());
            mostrarDialogo(painel, f.salvar, f.erro, f.nome, "Beneficiário cadastrado.",
                    () -> salvarPessoa(f.nome.getText().strip(), f.cpf.getText(),
                            f.cpfNaoInformado.isSelected(), f.telefone.getText().strip()));
        } catch (IllegalStateException e) {
            mensagem(aviso, e.getMessage());
        }
    }

    @FXML
    void abrirNovoEmprestimo() {
        FormEmprestimo f = new FormEmprestimo();
        try {
            DialogPane painel = carregar(FXML_NOVO_EMPRESTIMO, f);
            f.pessoa.setConverter(new StringConverter<>() {
                @Override public String toString(Beneficiario pessoa) {
                    return pessoa == null ? "" : identificarPessoa(pessoa);
                }

                @Override public Beneficiario fromString(String texto) {
                    return null;
                }
            });
            List<Beneficiario> cadastrados = beneficiarios.listarTodos();
            filtrarPessoasNoDialogo(f, cadastrados);
            f.buscaPessoa.textProperty().addListener((obs, anterior, atual) ->
                    filtrarPessoasNoDialogo(f, cadastrados));
            f.buscaPessoa.setOnKeyPressed(evento -> {
                if (evento.getCode() == KeyCode.DOWN && !f.pessoa.isDisabled()) {
                    f.pessoa.requestFocus();
                    f.pessoa.show();
                    evento.consume();
                }
            });
            f.item.getItems().setAll(estoque.keySet());
            f.item.valueProperty().addListener((obs, antigo, atual) -> f.saldo.setText(atual == null
                    ? "* Campos obrigatórios. Selecione o item para ver o saldo."
                    : "* Campos obrigatórios. Quantidade disponível: " + estoque.getOrDefault(atual, 0)));
            mostrarDialogo(painel, f.salvar, f.erro, f.buscaPessoa, "Empréstimo registrado.",
                    () -> salvarEmprestimo(f.pessoa.getValue(), f.item.getValue(), f.quantidade.getText()));
        } catch (IllegalStateException e) {
            mensagem(aviso, e.getMessage());
        }
    }

    @FXML
    private void abrirEstoque() {
        itemEstoque.setValue(null);
        itemEstoque.getEditor().clear();
        quantidadeEstoque.clear();
        atualizarSaldoEstoque();
        mensagem(aviso, "");
        mensagem(erroFormulario, "");
        exibir(formulario, true);
        rolagemEmprestimos.setVvalue(0);
        itemEstoque.requestFocus();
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

    // O clique em Salvar só fecha a caixa quando a gravação é concluída.
    private void mostrarDialogo(DialogPane painel, ButtonType salvar, Label erro,
            Node primeiroCampo, String mensagemSucesso, Runnable acao) {
        Dialog<ButtonType> dialogo = new Dialog<>();
        dialogo.setDialogPane(painel);
        BotoesDialogo.manterOrdemDeclarada(painel);
        dialogo.initOwner(rolagemEmprestimos.getScene().getWindow());
        dialogo.setTitle(painel.getHeaderText());
        dialogo.setOnShown(evento -> Platform.runLater(primeiroCampo::requestFocus));
        painel.lookupButton(salvar).addEventFilter(ActionEvent.ACTION, evento -> {
            try {
                acao.run();
            } catch (IllegalArgumentException | IllegalStateException e) {
                erro.setText(e.getMessage());
                evento.consume();
            }
        });
        if (dialogo.showAndWait().orElse(ButtonType.CANCEL) == salvar) {
            concluir(mensagemSucesso);
        }
    }

    @FXML
    private void cancelarFormulario() {
        exibir(formulario, false);
        mensagem(erroFormulario, "");
    }

    @FXML
    private void salvarFormulario() {
        if (!formulario.isVisible()) {
            return;
        }

        String sucesso;
        try {
            sucesso = salvarEstoque();
        } catch (IllegalArgumentException | IllegalStateException e) {
            mensagem(erroFormulario, e.getMessage());
            return;
        }

        cancelarFormulario();
        concluir(sucesso);
    }

    private void salvarPessoa(String nome, String cpfTexto, boolean cpfNaoInformado, String telefone) {
        if (nome.isEmpty() || nome.length() > 150) {
            throw new IllegalArgumentException("Informe o nome do beneficiário, com até 150 caracteres.");
        }
        if (telefone.length() > 20) {
            throw new IllegalArgumentException("Informe um telefone com até 20 caracteres.");
        }
        String cpf = cpfNaoInformado ? null : cpfValido(cpfTexto);
        if (cpf != null && beneficiarios.buscarPorCpf(cpf) != null) {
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
    }

    private void salvarEmprestimo(Beneficiario pessoa, String item, String quantidadeTexto) {
        if (pessoa == null) {
            throw new IllegalArgumentException("Selecione um beneficiário cadastrado.");
        }
        if (item == null) {
            throw new IllegalArgumentException("Selecione o item do empréstimo.");
        }
        int quantidade = quantidadePositiva(quantidadeTexto);
        Emprestimo emprestimo = new Emprestimo(pessoa, true, LocalDate.now());
        emprestimo.setCategoria(item);
        emprestimo.setQuantidade(quantidade);
        emprestimos.registrarNovoEmprestimo(emprestimo);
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
        confirmar.setContentText(identificarPessoa(emprestimo.getBeneficiario()) + "\n" + emprestimo.getCategoria()
                + " · Quantidade: " + emprestimo.getQuantidade());
        confirmar.getButtonTypes().setAll(ButtonType.CANCEL, ButtonType.OK);
        BotoesDialogo.manterOrdemDeclarada(confirmar.getDialogPane());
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
            if (abaPessoas.isSelected()) {
                atualizarPessoas();
            }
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

    private void atualizarPessoas() {
        pessoas = beneficiarios.listarTodos();
        filtrarPessoas();
    }

    private void filtrarPessoas() {
        List<Beneficiario> resultados = buscarPessoas(pessoas, campoBuscaPessoa.getText());
        tabelaPessoas.getItems().setAll(resultados);
        tabelaPessoas.sort();
        int total = resultados.size();
        totalPessoas.setText(total + (total == 1 ? " pessoa encontrada" : " pessoas encontradas"));
    }

    @FXML
    private void limparBuscaPessoa() {
        campoBuscaPessoa.clear();
        campoBuscaPessoa.requestFocus();
    }

    private static void filtrarPessoasNoDialogo(FormEmprestimo form, List<Beneficiario> cadastrados) {
        List<Beneficiario> resultados = buscarPessoas(cadastrados, form.buscaPessoa.getText());
        form.pessoa.getItems().setAll(resultados);
        form.pessoa.getSelectionModel().clearSelection();
        form.pessoa.setValue(null);
        form.pessoa.setDisable(resultados.isEmpty());
        if (cadastrados.isEmpty()) {
            form.pessoa.setPromptText("Cadastre uma pessoa primeiro");
        } else if (resultados.isEmpty()) {
            form.pessoa.setPromptText("Nenhum cadastro encontrado");
        } else {
            form.pessoa.setPromptText("Selecione um cadastro");
        }
    }

    private static List<Beneficiario> buscarPessoas(List<Beneficiario> cadastrados, String texto) {
        String busca = normalizar(texto == null ? "" : texto);
        String digitos = limparCpf(busca);
        boolean buscaNumerica = digitos.matches("\\d+");
        return cadastrados.stream()
                .filter(pessoa -> normalizar(pessoa.getNome()).contains(busca)
                        || (buscaNumerica && (Integer.toString(pessoa.getId()).equals(digitos)
                                || correspondeCpf(pessoa.getCpf(), digitos))))
                .toList();
    }

    private static boolean correspondeCpf(String cpf, String busca) {
        if (cpf == null) {
            return false;
        }
        String digitos = limparCpf(cpf);
        return digitos.equals(busca) || (busca.length() == 4 && digitos.endsWith(busca));
    }

    private static String cpfParaExibir(Beneficiario pessoa) {
        String cpf = pessoa.getCpf();
        if (cpf == null || cpf.isBlank()) {
            return "Não informado";
        }
        String digitos = limparCpf(cpf);
        return digitos.matches("\\d{11}")
                ? digitos.substring(0, 3) + "." + digitos.substring(3, 6) + "."
                        + digitos.substring(6, 9) + "-" + digitos.substring(9)
                : cpf;
    }

    private static String identificarPessoa(Beneficiario pessoa) {
        return pessoa.getNome() + " · cadastro " + pessoa.getId();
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
        if (cpf.isEmpty() || cpf.matches("0+")) {
            throw new IllegalArgumentException("Informe o CPF ou marque CPF não informado.");
        }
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
