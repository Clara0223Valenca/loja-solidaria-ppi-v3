# Loja Solidária Irmã Dulce — PPI v3

Sistema desktop para registrar doações, controlar empréstimos e preparar relatórios de prestação de contas. O projeto foi desenvolvido na disciplina de **Prática Profissional Integrada (PPI)** do curso de **Análise e Desenvolvimento de Sistemas (ADS)** do **Instituto Federal Farroupilha (IFFar), Campus Uruguaiana**.

A Loja Solidária Irmã Dulce atende famílias em situação de vulnerabilidade social por meio da doação e do empréstimo de roupas, calçados e outros itens. O sistema foi desenvolvido em parceria com a loja para facilitar o registro desses atendimentos e a elaboração dos relatórios encaminhados à Secretaria Municipal de Desenvolvimento Social (SEDES).

## Funcionalidades

- **Acesso e perfil** — Login com usuário e senha, identificação do usuário conectado e encerramento da sessão.
- **Tela inicial** — Atalhos para registrar entradas e saídas, iniciar um empréstimo e abrir o relatório mensal.
- **Doações** — Registro de entradas e saídas, consulta do saldo geral, acompanhamento das entradas por categoria e filtros de tipo e data no histórico.
- **Relatório mensal** — Prévia com entradas por categoria, saídas e atendimentos por dia e saldo geral atual. Permite salvar duas anotações por mês, sobre descartes e ações externas, e gerar o PDF.
- **Empréstimos** — Cadastro e busca de beneficiários, controle do estoque de empréstimos, registro de retiradas e devoluções, e consulta dos empréstimos ativos.
- **Estatísticas** — Comparativo mensal de doações recebidas e repassadas, totais de atendimentos, acompanhamento de empréstimos ativos há mais de sete dias e exportação em PDF.

Os formulários indicam os campos obrigatórios e mostram mensagens de validação junto aos dados preenchidos. O cabeçalho tem foco visível para quem navega com o teclado.

## Regras de negócio

- Uma **entrada** de doação exige categoria e quantidade. Uma **saída** registra a quantidade total repassada.
- Cada saída de doação gravada conta como **um atendimento**. Uma saída de 30 peças reduz o saldo geral em 30 unidades e soma um atendimento.
- O estoque de doações e o estoque de empréstimos são controlados separadamente. A retirada depende do saldo disponível.
- Cada empréstimo é vinculado a um beneficiário cadastrado. O CPF é opcional, e cada pessoa pode ter um empréstimo ativo por vez. A devolução é registrada pelo ID do empréstimo e repõe as unidades no estoque de empréstimos.

## Como executar no VS Code

### Requisitos

- **Windows**, **JDK 25** e **VS Code** com o pacote **Extension Pack for Java**.
- **JavaFX SDK 25.0.5**, com a pasta `lib` do SDK disponível.
- **XAMPP**, com o módulo **MySQL** iniciado.
- **MySQL Connector/J 9.7.0**, incluído na pasta [`lib` do projeto](lib/).
- **Microsoft Print to PDF** para gerar os relatórios em PDF.

### 1. Abra o projeto e confira o Java

Se você ainda precisa baixar o projeto, use o Git para clonar o [repositório v3](https://github.com/Clara0223Valenca/loja-solidaria-ppi-v3).

~~~powershell
git clone https://github.com/Clara0223Valenca/loja-solidaria-ppi-v3.git
~~~

Abra a pasta do projeto no VS Code. No PowerShell integrado, confira se `java` e `javac` apontam para o JDK 25.

~~~powershell
java -version
javac -version
~~~

### 2. Configure as bibliotecas do JavaFX

No painel **Java Projects → Referenced Libraries**, adicione os arquivos `.jar` da pasta `lib` do **SDK do JavaFX**. Em [`.vscode/settings.json`](.vscode/settings.json), substitua as referências ao caminho antigo do SDK pelo caminho do seu computador e mantenha a entrada `lib/**/*.jar`, que inclui o driver do banco.

Abra [`.vscode/launch.json`](.vscode/launch.json) e atualize o caminho de `--module-path` na configuração `Main`. Por exemplo, se o SDK estiver na unidade `F:`, os argumentos podem ficar assim.

~~~json
"vmArgs": "--module-path \"F:\\javafx-sdk-25.0.5\\lib\" --add-modules javafx.controls,javafx.fxml"
~~~

Se o VS Code indicar que o projeto da configuração `Main` não foi encontrado, remova a propriedade `projectName` dessa configuração. Ela identifica o projeto no ambiente onde a configuração foi criada.

### 3. Configure o XAMPP

Inicie o módulo **MySQL** no XAMPP. O projeto foi configurado para usar `localhost:3307`. Se o servidor estiver em outra porta, ajuste **as duas URLs** em [`ConexaoBanco.java`](src/model/dao/ConexaoBanco.java) e confira o usuário e a senha de conexão. Para criar o banco na primeira execução, esse usuário precisa ter permissão para criar e alterar a estrutura e gravar dados.

Para usar o **phpMyAdmin** com dados de demonstração, inicie também o **Apache**. Primeiro abra o aplicativo para que ele prepare as tabelas. Depois, selecione o banco `loja_solidaria` no phpMyAdmin.

### 4. Abra o sistema

Com o MySQL iniciado, abra [`src/Main.java`](src/Main.java) e clique em **Run Java** no VS Code. Em um banco recém-criado, use a conta inicial definida no final de [`src/banco.sql`](src/banco.sql). As credenciais de conexão com o servidor ficam em `ConexaoBanco.java`.

Se a aplicação mostrar **Falha ao preparar o banco**, confira o serviço MySQL no XAMPP, a porta e as credenciais em `ConexaoBanco.java`. O console do VS Code exibe o erro retornado.

### Compilação manual no PowerShell integrado

No explorador do VS Code, clique com o botão direito na pasta **`lib` do projeto** e escolha **Abrir no Terminal Integrado**. No PowerShell, execute o comando abaixo e ajuste o caminho do SDK se necessário.

~~~powershell
javac --module-path "F:\javafx-sdk-25.0.5\lib" --add-modules javafx.controls,javafx.fxml -cp ".\mysql-connector-j-9.7.0.jar" -sourcepath "..\src" -d "..\bin" "..\src\Main.java"
~~~

A opção `-cp` inclui o driver JDBC do MySQL, `-sourcepath` localiza as classes do projeto e `-d` grava a compilação em `bin`. Em seguida, volte a `Main.java` e use **Run Java** para iniciar a aplicação com as bibliotecas e os recursos configurados no VS Code.

## Como o banco é preparado

Quando a aplicação inicia, [`InicializadorBanco.java`](src/model/dao/InicializadorBanco.java) se conecta ao servidor pelo JDBC e executa [`src/banco.sql`](src/banco.sql). Os comandos `CREATE DATABASE IF NOT EXISTS` e `CREATE TABLE IF NOT EXISTS` criam o banco `loja_solidaria` e as tabelas que estiverem faltando. O script também insere as categorias e os registros iniciais.

Em uma instalação existente, o inicializador verifica se são necessários ajustes pontuais na estrutura. Por exemplo, se a coluna `cpf` ainda for obrigatória, ele executa um `ALTER TABLE` para permitir o cadastro de beneficiários sem CPF.

## Estrutura do projeto

- [`src/view`](src/view/) — Telas e diálogos em FXML, editáveis no Scene Builder.
- [`src/style`](src/style/) — Estilos da interface em CSS.
- [`src/controller`](src/controller/) — Eventos da interface, validação dos formulários, atualização das telas e geração dos relatórios.
- [`src/model`](src/model/) — Entidades de domínio como doação, empréstimo e beneficiário.
- [`src/model/dao`](src/model/dao/) — Consultas e gravações no banco por meio do JDBC.
- [`legado-console`](legado-console/) — Código da versão anterior em terminal.

## Equipe e agradecimentos

Projeto desenvolvido em grupo por estudantes de ADS do IFFar, Campus Uruguaiana, como atividade da Prática Profissional Integrada. Agradecemos à equipe da **Loja Solidária Irmã Dulce** pela colaboração no levantamento de requisitos, na validação das funcionalidades e no compartilhamento da rotina de atendimento da loja.
