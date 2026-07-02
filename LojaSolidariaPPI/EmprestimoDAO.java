import java.io.*;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

public class EmprestimoDAO implements GerenciadorArquivos{
    private static final String ARQUIVO_EMPRESTIMOS = "Emprestimos.csv";
    private static final String ARQUIVO_ESTOQUE_EMPRESTIMOS = "EstoqueParaEmprestimos.csv";

    private DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private BeneficiarioDAO beneficiarioDAO = new BeneficiarioDAO();

    @Override
    public String getNomeArquivo() {
        return ARQUIVO_EMPRESTIMOS;
    }

    // Cada linha de Emprestimos.csv não duplica mais nome/telefone do
    // beneficiário: guarda só o CPF (chave) e busca os dados completos em
    // Beneficiarios.csv.
    @Override
    public Emprestimos converterLinha(String linha) {
        String[] i = linha.split(",");

        if (i.length != 5) {
            return null;
        }

        String cpf = i[0].trim();
        int quantidade = Integer.parseInt(i[1].trim());
        String categoria = i[2].trim();
        boolean emprestado = Boolean.parseBoolean(i[3].trim());
        LocalDate data = LocalDate.parse(i[4].trim(), formatter);

        Beneficiario beneficiario = beneficiarioDAO.buscarPorCpf(cpf);

        if (beneficiario == null) {
            return null; // linha órfã: beneficiário não está mais cadastrado
        }

        Emprestimos emp = new Emprestimos(beneficiario, emprestado, data);
        emp.setCategoria(categoria);
        emp.setQuantidade(quantidade);

        return emp;
    }

    public List<Emprestimos> lerListaEmprestimos() {

        List<Emprestimos> lista = new ArrayList<>();

        for (String linha : lerLinhasArquivo(ARQUIVO_EMPRESTIMOS)) {

            Emprestimos emp = converterLinha(linha);

            if (emp != null) {
                lista.add(emp);
            }
        }

        return lista;
    }

    
    public void registrarNovoEmprestimo(Emprestimos emp) {
        adicionarLinha(ARQUIVO_EMPRESTIMOS, emp.toString());
    }

    
    public void salvarListaEmprestimos(List<Emprestimos> lista) {
        try (PrintWriter pw = new PrintWriter(new FileWriter(ARQUIVO_EMPRESTIMOS))) {

            for (Emprestimos emp : lista) {
                pw.println(emp.toString());
            }

        } catch (IOException e) {
            System.out.println("Erro ao salvar empréstimos: " + e.getMessage());
        }
    }

    public Map<String, Integer> lerArquivoEstoqueEmprestimos() {
        Map<String, Integer> emprestimos = new HashMap<>();

        try (BufferedReader br = new BufferedReader(new FileReader(ARQUIVO_ESTOQUE_EMPRESTIMOS))) {
            String linha;

            while ((linha = br.readLine()) != null) {
                String[] i = linha.split(",");

                if (i.length == 2) {
                    emprestimos.put(i[0].trim(), Integer.parseInt(i[1].trim()));
                }
            }

        } catch (IOException e) {
            System.out.println("Erro ao ler estoque de empréstimos: " + e.getMessage());
        }

        return emprestimos;
    }

    public void salvarArquivoEstoqueEmprestimos(Map<String, Integer> emprestimos) {
        try (PrintWriter pw = new PrintWriter(new FileWriter(ARQUIVO_ESTOQUE_EMPRESTIMOS))) {
            pw.println("Masculino," + emprestimos.getOrDefault("Masculino", 0));
            pw.println("Feminino," + emprestimos.getOrDefault("Feminino", 0));

        } catch (IOException e) {
            System.out.println("Erro ao salvar estoque de empréstimos: " + e.getMessage());
        }
    }
    
}
