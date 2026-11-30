CREATE DATABASE IF NOT EXISTS loja_solidaria
    CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

USE loja_solidaria;

CREATE TABLE IF NOT EXISTS usuarios (
    id INT AUTO_INCREMENT PRIMARY KEY,
    usuario VARCHAR(50) NOT NULL UNIQUE,
    senha VARCHAR(255) NOT NULL
) ENGINE = InnoDB;

CREATE TABLE IF NOT EXISTS beneficiarios (
    id INT AUTO_INCREMENT PRIMARY KEY,
    nome VARCHAR(150) NOT NULL,
    cpf VARCHAR(11) NOT NULL UNIQUE,
    telefone VARCHAR(20)
) ENGINE = InnoDB;

CREATE TABLE IF NOT EXISTS categorias (
    id INT AUTO_INCREMENT PRIMARY KEY,
    nome VARCHAR(50) NOT NULL UNIQUE
) ENGINE = InnoDB;

CREATE TABLE IF NOT EXISTS doacoes (
    id INT AUTO_INCREMENT PRIMARY KEY,
    tipo ENUM('ENTRADA', 'SAIDA') NOT NULL,
    categoria VARCHAR(50) DEFAULT NULL,
    quantidade INT NOT NULL,
    data_evento DATE NOT NULL,
    responsavel_id INT DEFAULT NULL,

    CONSTRAINT fk_doacoes_responsavel
        FOREIGN KEY (responsavel_id) REFERENCES usuarios (id),

    CONSTRAINT ck_doacoes_quantidade
        CHECK (quantidade > 0),

    CONSTRAINT ck_doacoes_tipo_categoria CHECK (
        (tipo = 'ENTRADA'
            AND categoria IS NOT NULL
            AND TRIM(categoria) NOT IN ('', '-'))
        OR
        (tipo = 'SAIDA' AND categoria IS NULL)
    )
) ENGINE = InnoDB;

CREATE TABLE IF NOT EXISTS estoque_emprestimos (
    id INT AUTO_INCREMENT PRIMARY KEY,
    categoria VARCHAR(50) NOT NULL UNIQUE,
    quantidade INT NOT NULL DEFAULT 0
) ENGINE = InnoDB;

CREATE TABLE IF NOT EXISTS emprestimos (
    id INT AUTO_INCREMENT PRIMARY KEY,
    beneficiario_id INT NOT NULL,
    categoria VARCHAR(50) NOT NULL,
    quantidade INT NOT NULL,
    emprestado BOOLEAN NOT NULL DEFAULT TRUE,
    data_evento DATE NOT NULL,

    CONSTRAINT fk_emprestimos_beneficiario
        FOREIGN KEY (beneficiario_id) REFERENCES beneficiarios (id)
        ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE = InnoDB;

CREATE TABLE IF NOT EXISTS anotacoes_relatorio_mensal (
    ano SMALLINT UNSIGNED NOT NULL,
    mes TINYINT UNSIGNED NOT NULL,
    observacoes_entradas TEXT,
    observacoes_acoes_externas TEXT,

    PRIMARY KEY (ano, mes),
    CONSTRAINT ck_anotacoes_mes CHECK (mes BETWEEN 1 AND 12)
) ENGINE = InnoDB;

-- Adiciona apenas as categorias que ainda não estão cadastradas.
INSERT INTO categorias (nome)
VALUES ('Masculinos'), ('Femininos'), ('Infantil'),
       ('Calçados'), ('Diversos'), ('Não especificado')
ON DUPLICATE KEY UPDATE id = id;

-- Cria os saldos iniciais sem zerar o estoque já registrado.
INSERT INTO estoque_emprestimos (categoria, quantidade)
VALUES ('Masculino', 0), ('Feminino', 0), ('Não especificado', 0)
ON DUPLICATE KEY UPDATE id = id;

-- Usuário padrão para acessar o sistema (só cria se ainda não existir).
INSERT INTO usuarios (usuario, senha)
VALUES ('admin', '123456')
ON DUPLICATE KEY UPDATE id = id;

