package br.com.fastshop.gan.fiscalentrada.service;

import java.time.LocalDate;
import org.springframework.stereotype.Service;

/**
 * Equivalente ao cálculo de data de corte do modo incremental de {@code AtuBaseSAP()}
 * (`libcontabil.prg:71-82`) — mantém um histórico rolante de **pelo menos** 60 dias em
 * {@code FSAPCTB}: se a menor data entre os arquivos pendentes for mais recente que
 * {@code hoje-60}, a data de corte do expurgo é forçada para {@code hoje-60} em vez da data do
 * arquivo mais antigo. Ver docs-claude/business-rules/09d-carga-doca-contabilizacao-sap.md, seção
 * 2.2.
 */
@Service
public class JanelaExpurgoFsapctbService {

    private static final int DIAS_HISTORICO_MINIMO = 60;

    public LocalDate calcularDataCorte(LocalDate menorDataArquivoPendente, LocalDate hoje) {
        LocalDate limite = hoje.minusDays(DIAS_HISTORICO_MINIMO);
        return menorDataArquivoPendente.isAfter(limite) ? limite : menorDataArquivoPendente;
    }
}
