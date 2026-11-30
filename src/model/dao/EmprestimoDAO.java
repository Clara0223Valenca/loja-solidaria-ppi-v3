package model.dao;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import model.Beneficiario;
import model.Emprestimo;

public class EmprestimoDAO {

    private static final String CONSULTA_EMPRESTIMOS = """
            SELECT e.id, e.beneficiario_id, e.categoria, e.quantidade, e.emprestado, e.data_evento,
                   b.nome, b.cpf, b.telefone
            FROM emprestimos e
            JOIN beneficiarios b ON b.id = e.beneficiario_id
            """;

    public Map<String, Integer> lerEstoqueEmprestimos() {
        Map<String, Integer> estoque = new LinkedHashMap<>();
        try (Connection conn = ConexaoBanco.getConnection();
                PreparedStatement ps = conn.prepareStatement(
                        "SELECT categoria, quantidade FROM estoque_emprestimos ORDER BY categoria");
                ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                estoque.put(rs.getString("categoria"), rs.getInt("quantidade"));
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Não foi possível consultar o estoque de empréstimos.", e);
        }
        return estoque;
    }

    public void atualizarEstoqueEmprestimo(String categoria, int quantidade) {
        try (Connection conn = ConexaoBanco.getConnection();
                PreparedStatement ps = conn.prepareStatement(
                        "UPDATE estoque_emprestimos SET quantidade = ? WHERE categoria = ?")) {
            ps.setInt(1, quantidade);
            ps.setString(2, categoria);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Não foi possível atualizar o estoque de empréstimos.", e);
        }
    }

    public void adicionarAoEstoque(String categoria, int quantidade) {
        validarItem(categoria, quantidade);
        try (Connection conexao = ConexaoBanco.getConnection()) {
            reporEstoque(conexao, categoria, quantidade);
        } catch (SQLException e) {
            throw new IllegalStateException("Não foi possível adicionar peças ao estoque de empréstimos.", e);
        }
    }

    public void registrarNovoEmprestimo(Emprestimo emprestimo) {
        var beneficiario = emprestimo.getBeneficiario();
        validarItem(emprestimo.getCategoria(), emprestimo.getQuantidade());
        if (beneficiario == null || beneficiario.getId() <= 0
                || emprestimo.getData() == null || !emprestimo.estaEmprestado()) {
            throw new IllegalArgumentException("Informe um beneficiário cadastrado para o novo empréstimo.");
        }

        int id = emTransacao("Não foi possível registrar o empréstimo.", conexao -> {
            int beneficiarioId = beneficiario.getId();
            // A trava serializa novos empréstimos do mesmo beneficiário.
            try (var consulta = conexao.prepareStatement("SELECT id FROM beneficiarios WHERE id = ? FOR UPDATE")) {
                consulta.setInt(1, beneficiarioId);
                try (var resultado = consulta.executeQuery()) {
                    if (!resultado.next()) {
                        throw new IllegalArgumentException("Beneficiário não encontrado.");
                    }
                }
            }

            try (var consulta = conexao.prepareStatement(
                    "SELECT id FROM emprestimos WHERE beneficiario_id = ? AND emprestado = TRUE LIMIT 1")) {
                consulta.setInt(1, beneficiarioId);
                try (var resultado = consulta.executeQuery()) {
                    if (resultado.next()) {
                        throw new IllegalArgumentException("Esta pessoa já tem um empréstimo ativo.");
                    }
                }
            }

            try (var atualizacao = conexao.prepareStatement("""
                    UPDATE estoque_emprestimos SET quantidade = quantidade - ?
                    WHERE categoria = ? AND quantidade >= ?
                    """)) {
                atualizacao.setInt(1, emprestimo.getQuantidade());
                atualizacao.setString(2, emprestimo.getCategoria());
                atualizacao.setInt(3, emprestimo.getQuantidade());
                if (atualizacao.executeUpdate() != 1) {
                    throw new IllegalArgumentException("Estoque insuficiente para o item selecionado.");
                }
            }

            try (var registro = conexao.prepareStatement("""
                    INSERT INTO emprestimos (beneficiario_id, categoria, quantidade, emprestado, data_evento)
                    VALUES (?, ?, ?, TRUE, ?)
                    """, Statement.RETURN_GENERATED_KEYS)) {
                registro.setInt(1, beneficiarioId);
                registro.setString(2, emprestimo.getCategoria());
                registro.setInt(3, emprestimo.getQuantidade());
                registro.setDate(4, Date.valueOf(emprestimo.getData()));
                registro.executeUpdate();
                try (var resultado = registro.getGeneratedKeys()) {
                    if (!resultado.next()) {
                        throw new SQLException("O banco não retornou o identificador do empréstimo.");
                    }
                    return resultado.getInt(1);
                }
            }
        });
        emprestimo.setId(id);
    }

    public List<Emprestimo> listarEmprestimos() {
        return consultarEmprestimos(" ORDER BY e.data_evento, e.id", "Não foi possível listar os empréstimos.");
    }

    public boolean possuiEmprestimoAtivo(String cpf) {
        try (Connection conn = ConexaoBanco.getConnection();
                var ps = conn.prepareStatement("""
                        SELECT e.id
                        FROM emprestimos e
                        JOIN beneficiarios b ON b.id = e.beneficiario_id
                        WHERE b.cpf = ? AND e.emprestado = TRUE
                        LIMIT 1
                        """)) {
            ps.setString(1, cpf);
            try (var rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Não foi possível consultar os empréstimos deste beneficiário.", e);
        }
    }

    public void registrarDevolucao(int id) {
        emTransacao("Não foi possível registrar a devolução.", conexao -> {
            devolver(conexao, id);
            return null;
        });
    }

    public void registrarDevolucao(String cpf) {
        emTransacao("Não foi possível registrar a devolução.", conexao -> {
            List<Integer> ativos = new ArrayList<>();
            try (var consulta = conexao.prepareStatement("""
                    SELECT e.id FROM emprestimos e
                    JOIN beneficiarios b ON b.id = e.beneficiario_id
                    WHERE b.cpf = ? AND e.emprestado = TRUE
                    FOR UPDATE
                    """)) {
                consulta.setString(1, cpf);
                try (var resultado = consulta.executeQuery()) {
                    while (resultado.next()) {
                        ativos.add(resultado.getInt("id"));
                    }
                }
            }
            if (ativos.isEmpty()) {
                throw new IllegalArgumentException("CPF não encontrado ou sem empréstimo ativo.");
            }
            for (int id : ativos) {
                devolver(conexao, id);
            }
            return null;
        });
    }

    private static void devolver(Connection conexao, int id) throws SQLException {
        String categoria;
        int quantidade;
        try (var consulta = conexao.prepareStatement("""
                SELECT categoria, quantidade FROM emprestimos
                WHERE id = ? AND emprestado = TRUE
                FOR UPDATE
                """)) {
            consulta.setInt(1, id);
            try (var resultado = consulta.executeQuery()) {
                if (!resultado.next()) {
                    throw new IllegalArgumentException("Este empréstimo já foi devolvido ou não existe.");
                }
                categoria = resultado.getString("categoria");
                quantidade = resultado.getInt("quantidade");
            }
        }
        try (var atualizacao = conexao.prepareStatement("UPDATE emprestimos SET emprestado = FALSE WHERE id = ?")) {
            atualizacao.setInt(1, id);
            atualizacao.executeUpdate();
        }
        if (quantidade > 0) {
            reporEstoque(conexao, categoria, quantidade);
        }
    }

    public List<Emprestimo> emprestimosAcimaDe7Dias() {
        return consultarEmprestimos(
                " WHERE e.emprestado = TRUE AND DATEDIFF(CURDATE(), e.data_evento) > 7 ORDER BY e.data_evento, e.id",
                "Não foi possível buscar empréstimos ativos há mais de 7 dias.");
    }

    public List<Emprestimo> devolucoesProximas() {
        return consultarEmprestimos("""
                 WHERE e.emprestado = TRUE AND DATEDIFF(CURDATE(), e.data_evento) BETWEEN 4 AND 7
                 ORDER BY e.data_evento, e.id
                """, "Não foi possível buscar os empréstimos ativos entre 4 e 7 dias.");
    }

    private List<Emprestimo> consultarEmprestimos(String filtro, String erro) {
        List<Emprestimo> lista = new ArrayList<>();
        try (Connection conn = ConexaoBanco.getConnection();
                PreparedStatement ps = conn.prepareStatement(CONSULTA_EMPRESTIMOS + filtro);
                ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                lista.add(montarEmprestimo(rs));
            }
        } catch (SQLException e) {
            throw new IllegalStateException(erro, e);
        }
        return lista;
    }

    private static Emprestimo montarEmprestimo(ResultSet rs) throws SQLException {
        Beneficiario beneficiario = new Beneficiario();
        beneficiario.setId(rs.getInt("beneficiario_id"));
        beneficiario.setNome(rs.getString("nome"));
        beneficiario.setCpf(rs.getString("cpf"));
        beneficiario.setTelefone(rs.getString("telefone"));

        Emprestimo emprestimo = new Emprestimo(beneficiario, rs.getBoolean("emprestado"),
                rs.getDate("data_evento").toLocalDate());
        emprestimo.setId(rs.getInt("id"));
        emprestimo.setCategoria(rs.getString("categoria"));
        emprestimo.setQuantidade(rs.getInt("quantidade"));
        return emprestimo;
    }

    private static void reporEstoque(Connection conexao, String categoria, int quantidade) throws SQLException {
        try (var comando = conexao.prepareStatement("""
                INSERT INTO estoque_emprestimos (categoria, quantidade) VALUES (?, ?)
                ON DUPLICATE KEY UPDATE quantidade = quantidade + ?
                """)) {
            comando.setString(1, categoria);
            comando.setInt(2, quantidade);
            comando.setInt(3, quantidade);
            comando.executeUpdate();
        }
    }

    private static void validarItem(String categoria, int quantidade) {
        if (categoria == null || categoria.isBlank() || categoria.length() > 50) {
            throw new IllegalArgumentException("Informe um item válido, com até 50 caracteres.");
        }
        if (quantidade <= 0) {
            throw new IllegalArgumentException("Informe uma quantidade maior que zero.");
        }
    }

    @FunctionalInterface
    private interface Operacao<T> {
        T executar(Connection conexao) throws SQLException;
    }

    private static <T> T emTransacao(String erro, Operacao<T> operacao) {
        try (Connection conexao = ConexaoBanco.getConnection()) {
            conexao.setAutoCommit(false);
            try {
                T resultado = operacao.executar(conexao);
                conexao.commit();
                return resultado;
            } catch (SQLException | RuntimeException falha) {
                try {
                    conexao.rollback();
                } catch (SQLException falhaRollback) {
                    falha.addSuppressed(falhaRollback);
                }
                throw falha;
            }
        } catch (SQLException e) {
            throw new IllegalStateException(erro, e);
        }
    }
}