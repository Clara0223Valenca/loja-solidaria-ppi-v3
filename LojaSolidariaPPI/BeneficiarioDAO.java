import java.util.ArrayList;
import java.util.List;

public class BeneficiarioDAO implements GerenciadorArquivos{

    private static final String ARQUIVO_BENEFICIARIOS = "Beneficiarios.csv";

    @Override
    public String getNomeArquivo() {
        return ARQUIVO_BENEFICIARIOS;
    }

    @Override
    public Beneficiario converterLinha(String linha) {
        String[] dados = linha.split(",");

        if (dados.length != 3) {
            return null;
        }

        Beneficiario beneficiario = new Beneficiario();
        beneficiario.setNome(dados[0].trim());
        beneficiario.setCpf(dados[1].trim());
        beneficiario.setTelefone(dados[2].trim());

        return beneficiario;
    }

    public List<Beneficiario> lerListaBeneficiarios() {
        List<Beneficiario> lista = new ArrayList<>();

        for (String linha : lerLinhasArquivo(ARQUIVO_BENEFICIARIOS)) {
            Beneficiario beneficiario = converterLinha(linha);

            if (beneficiario != null) {
                lista.add(beneficiario);
            }
        }

        return lista;
    }

    public void salvarBeneficiario(Beneficiario beneficiario) {
        adicionarLinha(ARQUIVO_BENEFICIARIOS, beneficiario.toString());
    }

    public Beneficiario buscarPorCpf(String cpf) {
        for (Beneficiario beneficiario : lerListaBeneficiarios()) {
            if (beneficiario.getCpf().equals(cpf)) {
                return beneficiario;
            }
        }
        return null;
    }
    
}
