package controller;

import java.io.File;
import java.text.Normalizer;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javafx.geometry.VPos;
import javafx.print.PageLayout;
import javafx.print.PageOrientation;
import javafx.print.Paper;
import javafx.print.Printer;
import javafx.print.PrinterJob;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import javafx.stage.FileChooser;
import javafx.stage.Window;

final class PdfRelatorioDoacoes {

    private static final String IMPRESSORA_PDF = "Microsoft Print to PDF";

    private PdfRelatorioDoacoes() {
    }

    static String gerar(Window dono, YearMonth periodo, String relatorio) {
        return gerar(dono, "relatorio-doacoes-" + periodo + ".pdf", relatorio);
    }

    static String gerar(Window dono, String nomeArquivo, String relatorio) {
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
            tarefa.getJobSettings().setJobName("Loja Solidária Irmã Dulce - " + nomeArquivo);
            tarefa.getJobSettings().setOutputFile(arquivo.getAbsolutePath());

            imprimirPaginas(tarefa, pagina, relatorio);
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

    private static void imprimirPaginas(PrinterJob tarefa, PageLayout pagina, String relatorio) {
        Font fonte = Font.font("Monospaced", 11);
        Text conteudo = new Text("Ág");
        conteudo.setFont(fonte);
        conteudo.setTextOrigin(VPos.TOP);
        conteudo.setLineSpacing(1);
        double altura = pagina.getPrintableHeight();
        double alturaLinha = conteudo.getLayoutBounds().getHeight() + conteudo.getLineSpacing();
        int linhasPorPagina = Math.max(1, (int) (altura / alturaLinha));
        List<String> linhas = quebrarLinhas(relatorio, fonte, pagina.getPrintableWidth());

        for (int inicio = 0; inicio < linhas.size();) {
            int fim = Math.min(inicio + linhasPorPagina, linhas.size());
            Text bloco = new Text();
            bloco.setFont(fonte);
            bloco.setTextOrigin(VPos.TOP);
            bloco.setLineSpacing(conteudo.getLineSpacing());

            // Mede o bloco para acomodar caracteres que usem uma fonte substituta.
            bloco.setText(String.join("\n", linhas.subList(inicio, fim)));
            while (bloco.getLayoutBounds().getHeight() > altura && fim > inicio + 1) {
                fim--;
                bloco.setText(String.join("\n", linhas.subList(inicio, fim)));
            }

            if (!tarefa.printPage(pagina, bloco)) {
                throw new IllegalStateException("Uma página do relatório não pôde ser impressa.");
            }
            inicio = fim;
        }
    }

    private static List<String> quebrarLinhas(String relatorio, Font fonte, double largura) {
        Text medidor = new Text("M");
        medidor.setFont(fonte);
        int colunas = Math.max(1, (int) (largura / medidor.getLayoutBounds().getWidth()));

        List<String> linhas = new ArrayList<>();
        String texto = Normalizer.normalize(relatorio.replace("\t", "    "), Normalizer.Form.NFC);
        for (String linha : texto.split("\\R", -1)) {
            int[] caracteres = linha.codePoints().toArray();
            if (caracteres.length == 0) {
                linhas.add("");
                continue;
            }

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

                linhas.add(new String(caracteres, inicio, fim - inicio));
                inicio = fim;
                while (inicio < caracteres.length && Character.isWhitespace(caracteres[inicio])) {
                    inicio++;
                }
            }
        }
        return linhas;
    }
}

