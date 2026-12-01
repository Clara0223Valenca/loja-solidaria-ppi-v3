package controller;

import java.io.File;
import java.text.Normalizer;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

import javafx.geometry.VPos;
import javafx.print.PageLayout;
import javafx.print.PageOrientation;
import javafx.print.Paper;
import javafx.print.Printer;
import javafx.print.PrinterJob;
import javafx.scene.Group;
import javafx.scene.paint.Color;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.StrokeType;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.scene.text.TextAlignment;
import javafx.stage.FileChooser;
import javafx.stage.Window;

final class PdfRelatorioDoacoes {

    record SaidaDia(LocalDate data, long pecas, int atendimentos) {}

    record RelatorioMensal(YearMonth periodo, Map<String, Long> entradas, List<SaidaDia> saidas,
            long estoque, String observacoes, String acoesExternas) {}

    private static final String IMPRESSORA_PDF = "Microsoft Print to PDF";
    private static final String LOJA = "Loja Solidária Irmã Dulce";
    private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");
    private static final DateTimeFormatter PERIODO = DateTimeFormatter.ofPattern("MMMM 'de' uuuu", PT_BR);
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/uuuu");
    private static final Font TITULO = Font.font("Arial", FontWeight.BOLD, 14);
    private static final Font DESTAQUE = Font.font("Arial", FontWeight.BOLD, 11);
    private static final Font TEXTO = Font.font("Arial", 11);
    private static final Font RODAPE = Font.font("Arial", 9);

    private PdfRelatorioDoacoes() {
    }

    static String gerar(Window dono, RelatorioMensal relatorio) {
        return imprimir(dono, "relatorio-doacoes-" + relatorio.periodo() + ".pdf",
                pagina -> montarMensal(relatorio, pagina.getPrintableWidth(), pagina.getPrintableHeight()));
    }

    static String gerar(Window dono, String nomeArquivo, String relatorio) {
        return imprimir(dono, nomeArquivo,
                pagina -> montarPaginas(relatorio, pagina.getPrintableWidth(), pagina.getPrintableHeight()));
    }

    private static String imprimir(Window dono, String nomeArquivo,
            Function<PageLayout, List<Group>> montar) {
        Printer impressora = Printer.getAllPrinters().stream()
                .filter(item -> IMPRESSORA_PDF.equalsIgnoreCase(item.getName()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "A impressora virtual Microsoft Print to PDF não está disponível."));

        FileChooser seletor = new FileChooser();
        seletor.setTitle("Gerar PDF do relatório");
        seletor.setInitialFileName(nomeArquivo);
        seletor.getExtensionFilters().add(new FileChooser.ExtensionFilter("Arquivo PDF", "*.pdf"));
        File arquivo = seletor.showSaveDialog(dono);
        if (arquivo == null) {
            return null;
        }
        if (!arquivo.getName().toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            throw new IllegalStateException("Escolha um nome de arquivo que termine em .pdf.");
        }

        PrinterJob tarefa = PrinterJob.createPrinterJob(impressora);
        if (tarefa == null) {
            throw new IllegalStateException("Não foi possível iniciar a geração do PDF.");
        }

        try {
            PageLayout pagina = impressora.createPageLayout(
                    Paper.A4, PageOrientation.PORTRAIT, Printer.MarginType.DEFAULT);
            tarefa.getJobSettings().setPageLayout(pagina);
            tarefa.getJobSettings().setJobName(LOJA + " - " + nomeArquivo);
            tarefa.getJobSettings().setOutputFile(arquivo.getAbsolutePath());

            for (Group folha : montar.apply(pagina)) {
                if (!tarefa.printPage(pagina, folha)) {
                    throw new IllegalStateException("Uma página do relatório não pôde ser impressa.");
                }
            }
            if (!tarefa.endJob()) {
                throw new IllegalStateException("A fila de impressão recusou o relatório.");
            }
        } catch (RuntimeException erro) {
            tarefa.cancelJob();
            throw new IllegalStateException(
                    "O Windows não conseguiu gerar o PDF. Verifique a pasta escolhida e tente novamente.", erro);
        }

        return "Relatório enviado para geração do PDF: " + arquivo.getName();
    }

    private static List<Group> montarMensal(RelatorioMensal relatorio, double largura, double altura) {
        String mes = PERIODO.format(relatorio.periodo()).toUpperCase(PT_BR);
        Documento documento = new Documento("RELATÓRIO MENSAL - " + LOJA.toUpperCase(PT_BR), largura, altura);
        NumberFormat numeros = NumberFormat.getIntegerInstance(PT_BR);

        var recebidas = new ArrayList<List<String>>();
        relatorio.entradas().forEach((categoria, quantidade) ->
                recebidas.add(List.of(categoria, numeros.format(quantidade))));
        long totalRecebido = relatorio.entradas().values().stream().mapToLong(Long::longValue).sum();
        recebidas.add(List.of("TOTAL RECEBIDO", numeros.format(totalRecebido)));
        documento.tabela("DOAÇÕES RECEBIDAS NO MÊS DE " + mes,
                List.of("Categoria", "Itens"), recebidas, new double[]{0.72, 0.28});

        documento.observacoes("Observações e descartes", relatorio.observacoes());

        var saidas = new ArrayList<List<String>>();
        long pecas = 0;
        long atendimentos = 0;
        for (SaidaDia dia : relatorio.saidas()) {
            pecas += dia.pecas();
            atendimentos += dia.atendimentos();
            saidas.add(List.of(DATA.format(dia.data()), numeros.format(dia.pecas()),
                    numeros.format(dia.atendimentos())));
        }
        if (saidas.isEmpty()) {
            saidas.add(List.of("Sem saídas", "0", "0"));
        }
        saidas.add(List.of("TOTAL", numeros.format(pecas), numeros.format(atendimentos)));
        documento.tabela("SAÍDAS NO MÊS DE " + mes,
                List.of("Dia", "Itens", "Atendimentos"), saidas, new double[]{0.34, 0.33, 0.33});

        documento.paragrafo("Estoque geral atual: " + numeros.format(relatorio.estoque()) + " peças", DESTAQUE);
        documento.observacoes("Ações externas e outras observações", relatorio.acoesExternas());
        return documento.finalizar();
    }

    private static List<Group> montarPaginas(String relatorio, double largura, double altura) {
        String[] linhas = relatorio.strip().split("\\R", -1);
        int inicio = LOJA.equals(linhas[0]) ? 1 : 0;
        String titulo = inicio < linhas.length ? linhas[inicio] : "Relatório";
        Documento documento = new Documento(LOJA.toUpperCase(PT_BR) + "\n"
                + titulo.replace(" — ", " - ").toUpperCase(PT_BR), largura, altura);
        for (int i = inicio + 1; i < linhas.length; i++) {
            String linha = linhas[i];
            Font fonte = linha.startsWith("Total ") || linha.startsWith("Saldo do período:")
                    ? DESTAQUE : TEXTO;
            documento.paragrafo(linha, fonte);
        }
        return documento.finalizar();
    }

    private static Text texto(String valor, Font fonte, double largura, TextAlignment alinhamento) {
        Text texto = new Text(valor);
        texto.setTextOrigin(VPos.TOP);
        texto.setFont(fonte);
        texto.setFill(Color.BLACK);
        texto.setWrappingWidth(largura);
        texto.setTextAlignment(alinhamento);
        return texto;
    }

    private static final class Documento {
        private final String titulo;
        private final double largura;
        private final double altura;
        private final List<Group> paginas = new ArrayList<>();
        private Group pagina;
        private double y;

        Documento(String titulo, double largura, double altura) {
            this.titulo = titulo;
            this.largura = largura;
            this.altura = altura;
            novaPagina();
        }

        private void novaPagina() {
            Text cabecalho = texto(titulo, TITULO, largura, TextAlignment.CENTER);
            pagina = new Group(cabecalho);
            paginas.add(pagina);
            y = cabecalho.getLayoutBounds().getHeight() + 23;
        }

        void tabela(String titulo, List<String> colunas, List<List<String>> dados, double[] proporcoes) {
            for (int i = 0; i < dados.size(); i++) {
                Group linha = linha(dados.get(i), proporcoes, i == dados.size() - 1 ? DESTAQUE : TEXTO);
                if (i == 0 || !cabe(alturaDo(linha))) {
                    Group faixa = linha(List.of(titulo), new double[]{1}, DESTAQUE);
                    Group cabecalho = linha(colunas, proporcoes, DESTAQUE);
                    if (!cabe(alturaDo(faixa) + alturaDo(cabecalho) + alturaDo(linha))) {
                        novaPagina();
                    }
                    adicionar(faixa);
                    adicionar(cabecalho);
                }
                adicionar(linha);
            }
            y += 15;
        }

        private Group linha(List<String> valores, double[] proporcoes, Font fonte) {
            List<Text> celulas = new ArrayList<>();
            double alturaLinha = 22;
            double x = 0;
            for (int i = 0; i < valores.size(); i++) {
                double espaco = largura * proporcoes[i];
                Text celula = texto(valores.get(i), fonte, espaco - 12, TextAlignment.CENTER);
                celula.setX(x + 6);
                celulas.add(celula);
                alturaLinha = Math.max(alturaLinha, celula.getLayoutBounds().getHeight() + 8);
                x += espaco;
            }

            Rectangle contorno = new Rectangle(largura, alturaLinha, Color.TRANSPARENT);
            contorno.setStroke(Color.BLACK);
            contorno.setStrokeType(StrokeType.INSIDE);
            contorno.setStrokeWidth(0.6);
            Group resultado = new Group(contorno);
            x = 0;
            for (int i = 0; i < celulas.size(); i++) {
                if (i > 0) {
                    Line divisor = new Line(x, 0, x, alturaLinha);
                    divisor.setStrokeWidth(0.6);
                    resultado.getChildren().add(divisor);
                }
                Text celula = celulas.get(i);
                celula.setY((alturaLinha - celula.getLayoutBounds().getHeight()) / 2);
                resultado.getChildren().add(celula);
                x += largura * proporcoes[i];
            }
            return resultado;
        }

        void observacoes(String titulo, String valor) {
            if (!cabe(48)) {
                novaPagina();
            }
            paragrafo(titulo, DESTAQUE);
            paragrafo(valor, TEXTO);
            y += 13;
        }

        void paragrafo(String valor, Font fonte) {
            String corrigido = Normalizer.normalize(valor, Normalizer.Form.NFC).replace("\t", "    ");
            for (String linha : corrigido.split("\\R", -1)) {
                if (linha.isBlank()) {
                    y += 7;
                    continue;
                }
                for (String trecho : quebrarLinha(linha, fonte, largura)) {
                    Text texto = texto(trecho, fonte, largura, TextAlignment.LEFT);
                    double alturaTexto = texto.getLayoutBounds().getHeight() + 3;
                    if (!cabe(alturaTexto)) {
                        novaPagina();
                    }
                    texto.setY(y);
                    pagina.getChildren().add(texto);
                    y += alturaTexto;
                }
            }
        }

        private boolean cabe(double espaco) {
            return y + espaco < altura - 29;
        }

        private static double alturaDo(Group grupo) {
            return grupo.getLayoutBounds().getHeight();
        }

        private void adicionar(Group grupo) {
            grupo.setLayoutY(y);
            pagina.getChildren().add(grupo);
            y += alturaDo(grupo);
        }

        List<Group> finalizar() {
            for (int i = 0; i < paginas.size(); i++) {
                Text rodape = texto("Página " + (i + 1) + " de " + paginas.size(),
                        RODAPE, largura, TextAlignment.RIGHT);
                rodape.setY(altura - 15);
                paginas.get(i).getChildren().add(rodape);
            }
            return paginas;
        }
    }

    private static List<String> quebrarLinha(String linha, Font fonte, double largura) {
        Text medidor = new Text(linha);
        medidor.setFont(fonte);
        if (medidor.getLayoutBounds().getWidth() <= largura) {
            return List.of(linha);
        }

        int[] caracteres = linha.codePoints().toArray();
        List<String> trechos = new ArrayList<>();
        medidor.setText("M");
        int colunas = Math.max(1, (int) (largura / medidor.getLayoutBounds().getWidth()));

        for (int inicio = 0; inicio < caracteres.length;) {
            int fim = Math.min(inicio + colunas, caracteres.length);
            medidor.setText(new String(caracteres, inicio, fim - inicio));
            while (fim > inicio + 1 && medidor.getLayoutBounds().getWidth() > largura) {
                fim--;
                medidor.setText(new String(caracteres, inicio, fim - inicio));
            }
            if (fim < caracteres.length && !Character.isWhitespace(caracteres[fim])) {
                int espaco = fim - 1;
                while (espaco > inicio && !Character.isWhitespace(caracteres[espaco])) {
                    espaco--;
                }
                if (espaco > inicio) {
                    fim = espaco;
                }
            }
            trechos.add(new String(caracteres, inicio, fim - inicio));
            inicio = fim;
            while (inicio < caracteres.length && Character.isWhitespace(caracteres[inicio])) {
                inicio++;
            }
        }
        return trechos;
    }
}