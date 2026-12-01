package model.dao;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import model.Beneficiario;

public class BeneficiarioDAO {

    public void salvarBeneficiario(Beneficiario b) {
        String sql = "INSERT INTO beneficiarios (nome, cpf, telefone) VALUES (?, ?, ?)";

        try (Connection conn = ConexaoBanco.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

            ps.setString(1, b.getNome());
            String cpf = b.getCpf();
            ps.setString(2, cpf == null || cpf.isBlank() ? null : cpf.strip());
            ps.setString(3, b.getTelefone());
            ps.executeUpdate();

            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    b.setId(rs.getInt(1));
                }
            }

        } catch (SQLException e) {
            if (e.getErrorCode() == 1062) {
                throw new IllegalArgumentException("Já existe uma pessoa cadastrada com esse CPF.", e);
            }
            throw new IllegalStateException("Não foi possível cadastrar a pessoa.", e);
        }
    }

    public Beneficiario buscarPorCpf(String cpf) {
        if (cpf == null || cpf.isBlank()) {
            return null;
        }

        String sql = "SELECT * FROM beneficiarios WHERE cpf = ?";

        try (Connection conn = ConexaoBanco.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, cpf.strip());

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return montarBeneficiario(rs);
                }
            }

        } catch (SQLException e) {
            throw new IllegalStateException("Não foi possível buscar o CPF.", e);
        }
        return null;
    }

    public List<Beneficiario> listarTodos() {
        String sql = "SELECT * FROM beneficiarios ORDER BY nome, id";
        List<Beneficiario> lista = new ArrayList<>();

        try (Connection conn = ConexaoBanco.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                lista.add(montarBeneficiario(rs));
            }

        } catch (SQLException e) {
            throw new IllegalStateException("Não foi possível carregar as pessoas cadastradas.", e);
        }
        return lista;
    }

    private Beneficiario montarBeneficiario(ResultSet rs) throws SQLException {
        Beneficiario b = new Beneficiario();
        b.setId(rs.getInt("id"));
        b.setNome(rs.getString("nome"));
        b.setCpf(rs.getString("cpf"));
        b.setTelefone(rs.getString("telefone"));
        return b;
    }
}
