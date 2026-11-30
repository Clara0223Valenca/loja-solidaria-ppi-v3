package model.dao;

import java.sql.SQLException;
import java.util.Optional;

import model.Usuario;

public class UsuarioDAO {

    public Optional<Usuario> autenticar(String nome, String senha) {
        String sql = "SELECT id, usuario FROM usuarios WHERE usuario = ? AND senha = ?";

        try (var conexao = ConexaoBanco.getConnection();
             var consulta = conexao.prepareStatement(sql)) {
            consulta.setString(1, nome);
            consulta.setString(2, senha);

            try (var resultado = consulta.executeQuery()) {
                if (resultado.next()) {
                    return Optional.of(new Usuario(resultado.getInt("id"), resultado.getString("usuario")));
                }
                return Optional.empty();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Não foi possível acessar o banco de dados.", e);
        }
    }
}