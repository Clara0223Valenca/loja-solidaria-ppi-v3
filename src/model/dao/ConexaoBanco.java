package model.dao;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public class ConexaoBanco {

    private static final String URL = "jdbc:mysql://localhost:3307/loja_solidaria";
    private static final String USUARIO = "root";
    private static final String SENHA = "";

    // retira o try catch pois a main já sabe lidar com o erro (abre janela)
    public static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(URL, USUARIO, SENHA);
    }

    static Connection getConnectionServidor() throws SQLException {
        return DriverManager.getConnection(
                "jdbc:mysql://localhost:3307/?connectTimeout=5000",
                USUARIO,
                SENHA);
    }

}