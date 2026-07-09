import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
// DAO(  DATA ACESS OBJECT)
public class DoacaoDAO extends GerenciadorArquivos {

    private static final String ARQUIVO_ESTOQUE = "EstoqueDoacoes.csv";

    private DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    @Override
    public String getNomeArquivo() {
        return ARQUIVO_ESTOQUE;
    }

    @Override
    public Doacao converterLinha(String linha) {
        String[] dados = linha.split(",");

        if (dados.length != 4) {
            return null;
        }

        String tipo = dados[0].trim();
        String categoria = dados[1].trim();
        int quantidade = Integer.parseInt(dados[2].trim());
        LocalDate dataEvento = LocalDate.parse(dados[3].trim(), formatter);

        return new Doacao(tipo, categoria, quantidade, dataEvento);

    }
    // lê infos salvas no arquivo de texto e transforma em uma lista de objetos
    public List<Doacao> lerListaEstoque() {

        List<Doacao> lista = new ArrayList<>();

        for (String linha : lerLinhasArquivo(ARQUIVO_ESTOQUE)) {

            Doacao estoque = converterLinha(linha);

            if (estoque != null) {
                lista.add(estoque);
            }
        } 

        return lista;
    }
    // grava toda nova doação
    public void salvarRegistro(Doacao novoRegistro) {

        adicionarLinha(ARQUIVO_ESTOQUE, novoRegistro.toString());
    }
}
