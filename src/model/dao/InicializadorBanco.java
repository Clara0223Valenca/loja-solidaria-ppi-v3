package model.dao;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;

public final class InicializadorBanco {

    private InicializadorBanco() {
    }

    public static void inicializar() throws IOException, SQLException {
        String sql;

        try (var arquivo = InicializadorBanco.class.getResourceAsStream("/banco.sql")) {
            if (arquivo == null) {
                throw new IOException("banco.sql não encontrado. Coloque o arquivo em src.");
            }

            sql = new String(arquivo.readAllBytes(), StandardCharsets.UTF_8);
        }

        if (sql.startsWith("\uFEFF")) {
            sql = sql.substring(1);
        }

        // O script do projeto usa comentários em linhas próprias.
        sql = sql.replaceAll("(?m)^\\h*--[^\\r\\n]*", "");

        try (var conexao = ConexaoBanco.getConnectionServidor()) {
            for (String trecho : sql.split(";")) {
                String comando = trecho.strip();

                if (comando.isEmpty()) {
                    continue;
                }

                if (comando.equalsIgnoreCase("USE loja_solidaria")) {
                    conexao.setCatalog("loja_solidaria");
                    continue;
                }

                try (var consulta = conexao.createStatement()) {
                    consulta.execute(comando);
                }
            }
        }
    }
}
