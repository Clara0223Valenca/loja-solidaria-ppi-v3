package model.dao;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

import model.Doacao;

public class DoacaoDAO {

    public record Movimento(Doacao doacao, String responsavel) {}

    public record Anotacoes(String entradas, String acoesExternas) {}

    public void salvar(Doacao doacao) {
        salvar(doacao, null);
    }

    public void salvar(Doacao doacao, Integer responsavelId) {
        validarDoacao(doacao);
        String sql = """
                INSERT INTO doacoes (tipo, categoria, quantidade, data_evento, responsavel_id)
                VALUES (?, ?, ?, ?, ?)
                """;

        try (Connection conn = ConexaoBanco.getConnection()) {
            String categoria = doacao.getCategoria();
            if ("SAIDA".equals(doacao.getTipo())) {
                bloquearSaidas(conn);
                long saldo = calcularEstoque(conn);
                if (saldo < doacao.getQuantidade()) {
                    throw new IllegalArgumentException("Estoque insuficiente. Disponível: " + saldo + ".");
                }
            } else {
                categoria = buscarCategoria(conn, categoria);
            }

            try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, doacao.getTipo());
                ps.setString(2, categoria);
                ps.setInt(3, doacao.getQuantidade());
                ps.setDate(4, Date.valueOf(doacao.getData()));
                ps.setObject(5, responsavelId, Types.INTEGER);
                ps.executeUpdate();

                try (ResultSet rs = ps.getGeneratedKeys()) {
                    if (rs.next()) {
                        doacao.setId(rs.getInt(1));
                    }
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Não foi possível salvar a doação. Confira os registros antes de tentar novamente.", e);
        }
    }

    private static void validarDoacao(Doacao doacao) {
        if (doacao == null || doacao.getData() == null || doacao.getQuantidade() <= 0) {
            throw new IllegalArgumentException("Informe uma quantidade maior que zero e uma data válida.");
        }
        String categoria = doacao.getCategoria();
        if ("ENTRADA".equals(doacao.getTipo())) {
            if (categoria == null || categoria.isBlank()) {
                throw new IllegalArgumentException("Selecione uma categoria para a entrada.");
            }
        } else if (!"SAIDA".equals(doacao.getTipo()) || categoria != null) {
            throw new IllegalArgumentException("A saída deve ser registrada sem categoria.");
        }
    }

    private static String buscarCategoria(Connection conn, String categoria) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT nome FROM categorias WHERE nome = ?")) {
            ps.setString(1, categoria);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getString("nome");
                }
            }
        }
        throw new IllegalArgumentException("Selecione uma categoria cadastrada.");
    }

    private static void bloquearSaidas(Connection conn) throws SQLException {
        // A conexão física mantém o bloqueio até terminar o registro.
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT GET_LOCK('loja_solidaria.estoque_doacoes', 2)");
                ResultSet rs = ps.executeQuery()) {
            if (!rs.next() || rs.getInt(1) != 1) {
                throw new IllegalStateException("O estoque está sendo atualizado. Tente novamente em instantes.");
            }
        }
    }

    public int calcularEstoqueTotal() {
        try (Connection conn = ConexaoBanco.getConnection()) {
            return Math.toIntExact(calcularEstoque(conn));
        } catch (SQLException e) {
            throw new IllegalStateException("Não foi possível consultar o saldo do estoque.", e);
        }
    }

    private static long calcularEstoque(Connection conn) throws SQLException {
        String sql = """
                SELECT COALESCE(SUM(CASE tipo
                    WHEN 'ENTRADA' THEN quantidade
                    WHEN 'SAIDA' THEN -CAST(quantidade AS SIGNED)
                    ELSE 0 END), 0) AS total
                FROM doacoes
                """;
        try (PreparedStatement ps = conn.prepareStatement(sql);
                ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getLong("total");
        }
    }

    public List<Doacao> listarTodas() {
        List<Doacao> doacoes = new ArrayList<>();
        for (Movimento movimento : consultarMovimentos()) {
            doacoes.add(movimento.doacao());
        }
        return doacoes;
    }

    public List<Movimento> listarMovimentos() {
        return consultarMovimentos().reversed();
    }

    private List<Movimento> consultarMovimentos() {
        String sql = """
                SELECT d.id, d.tipo, d.categoria, d.quantidade, d.data_evento,
                       u.usuario AS responsavel
                FROM doacoes d
                LEFT JOIN usuarios u ON u.id = d.responsavel_id
                ORDER BY d.data_evento, d.id
                """;
        List<Movimento> movimentos = new ArrayList<>();
        try (Connection conn = ConexaoBanco.getConnection();
                PreparedStatement ps = conn.prepareStatement(sql);
                ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Doacao doacao = new Doacao(rs.getString("tipo"), rs.getString("categoria"),
                        rs.getInt("quantidade"), rs.getDate("data_evento").toLocalDate());
                doacao.setId(rs.getInt("id"));
                movimentos.add(new Movimento(doacao, rs.getString("responsavel")));
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Não foi possível consultar os registros de doações.", e);
        }
        return movimentos;
    }

    public List<String> listarCategorias() {
        List<String> categorias = new ArrayList<>();
        try (Connection conn = ConexaoBanco.getConnection();
                PreparedStatement ps = conn.prepareStatement("SELECT nome FROM categorias ORDER BY id");
                ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                categorias.add(rs.getString("nome"));
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Não foi possível consultar as categorias de doações.", e);
        }
        return categorias;
    }

    public List<Integer> listarAnosAnotacoes() {
        List<Integer> anos = new ArrayList<>();
        try (Connection conn = ConexaoBanco.getConnection();
                PreparedStatement ps = conn.prepareStatement("SELECT DISTINCT ano FROM anotacoes_relatorio_mensal");
                ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                anos.add(rs.getInt("ano"));
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Não foi possível consultar os anos com anotações.", e);
        }
        return anos;
    }

    public Anotacoes lerAnotacoes(YearMonth periodo) {
        String sql = """
                SELECT COALESCE(observacoes_entradas, '') AS entradas,
                       COALESCE(observacoes_acoes_externas, '') AS acoes
                FROM anotacoes_relatorio_mensal
                WHERE ano = ? AND mes = ?
                """;
        try (Connection conn = ConexaoBanco.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, periodo.getYear());
            ps.setInt(2, periodo.getMonthValue());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return new Anotacoes(rs.getString("entradas"), rs.getString("acoes"));
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Não foi possível carregar as anotações do mês.", e);
        }
        return new Anotacoes("", "");
    }

    public void salvarAnotacoes(YearMonth periodo, Anotacoes anotacoes) {
        String sql = """
                INSERT INTO anotacoes_relatorio_mensal
                    (ano, mes, observacoes_entradas, observacoes_acoes_externas)
                VALUES (?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE observacoes_entradas = ?, observacoes_acoes_externas = ?
                """;
        try (Connection conn = ConexaoBanco.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, periodo.getYear());
            ps.setInt(2, periodo.getMonthValue());
            ps.setString(3, anotacoes.entradas());
            ps.setString(4, anotacoes.acoesExternas());
            ps.setString(5, anotacoes.entradas());
            ps.setString(6, anotacoes.acoesExternas());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Não foi possível salvar as anotações do mês.", e);
        }
    }
}
