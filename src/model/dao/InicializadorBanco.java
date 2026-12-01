package model.dao;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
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
            bloquearInicializacao(conexao);
            for (String trecho : sql.split(";")) {
                String comando = trecho.strip();

                if (comando.isEmpty()) {
                    continue;
                }

                if (comando.equalsIgnoreCase("USE loja_solidaria")) {
                    conexao.setCatalog("loja_solidaria");
                    corrigirCategoriasDuplicadas(conexao);
                    continue;
                }

                try (var consulta = conexao.createStatement()) {
                    consulta.execute(comando);
                }
            }
            permitirCpfOpcional(conexao);
        }
    }

    private static void bloquearInicializacao(Connection conexao) throws SQLException {
        // A trava pertence à conexão e é liberada quando ela fecha.
        try (var comando = conexao.createStatement();
             var resultado = comando.executeQuery("SELECT GET_LOCK('loja_solidaria.inicializacao', 10)")) {
            if (!resultado.next() || resultado.getInt(1) != 1) {
                throw new SQLException("Outra instância está preparando o banco. Tente abrir novamente.");
            }
        }
    }

    private static void corrigirCategoriasDuplicadas(Connection conexao) throws SQLException {
        String tabelas = """
                SELECT 1 FROM information_schema.TABLES
                WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'categorias'
                """;
        if (!existeResultado(conexao, tabelas)) {
            return;
        }

        String indices = """
                SELECT INDEX_NAME FROM information_schema.STATISTICS
                WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'categorias' AND NON_UNIQUE = 0
                GROUP BY INDEX_NAME
                HAVING COUNT(*) = 1 AND MAX(COLUMN_NAME) = 'nome' AND COUNT(SUB_PART) = 0
                """;
        if (existeResultado(conexao, indices)) {
            return;
        }

        String referencias = """
                SELECT 1 FROM information_schema.KEY_COLUMN_USAGE
                WHERE REFERENCED_TABLE_SCHEMA = DATABASE() AND REFERENCED_TABLE_NAME = 'categorias'
                """;
        if (existeResultado(conexao, referencias)) {
            throw new SQLException("A tabela de categorias tem vínculos por chave estrangeira. Revise esses vínculos antes de corrigir os nomes.");
        }

        try (var comando = conexao.createStatement()) {
            // A menor chave preserva o primeiro cadastro de cada nome.
            comando.executeUpdate("""
                    DELETE duplicada FROM categorias duplicada
                    JOIN categorias original ON original.nome = duplicada.nome AND original.id < duplicada.id
                    """);
            comando.execute("ALTER TABLE categorias ADD CONSTRAINT uq_categorias_nome UNIQUE (nome)");
        }
    }

    private static boolean existeResultado(Connection conexao, String sql) throws SQLException {
        try (var consulta = conexao.createStatement();
             var resultado = consulta.executeQuery(sql)) {
            return resultado.next();
        }
    }

    private static void permitirCpfOpcional(Connection conexao) throws SQLException {
        String sql = """
                SELECT IS_NULLABLE
                FROM information_schema.COLUMNS
                WHERE TABLE_SCHEMA = DATABASE()
                  AND TABLE_NAME = 'beneficiarios' AND COLUMN_NAME = 'cpf'
                """;

        boolean alteracaoNecessaria;
        try (var consulta = conexao.prepareStatement(sql);
             var resultado = consulta.executeQuery()) {
            alteracaoNecessaria = resultado.next() && "NO".equals(resultado.getString(1));
        }

        if (alteracaoNecessaria) {
            try (var comando = conexao.createStatement()) {
                comando.execute("ALTER TABLE beneficiarios MODIFY COLUMN cpf VARCHAR(11) NULL DEFAULT NULL");
            }
        }
    }
}
