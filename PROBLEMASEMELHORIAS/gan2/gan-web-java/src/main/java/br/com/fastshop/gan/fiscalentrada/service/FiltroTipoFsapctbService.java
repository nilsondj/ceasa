package br.com.fastshop.gan.fiscalentrada.service;

import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * Equivalente ao filtro {@code TIPO IN ("DR", "KR")} de {@code atualizabasectb.prg} — qualquer
 * outro valor de {@code FSAPCTB->TIPO} (ex. {@code "DZ"}/{@code "ZQ"}) é ignorado por esta fila
 * específica, mesmo estando presente na tabela. Ver
 * docs-claude/business-rules/09d-carga-doca-contabilizacao-sap.md, seção 2.4.
 */
@Service
public class FiltroTipoFsapctbService {

    private static final Set<String> TIPOS_ELEGIVEIS = Set.of("DR", "KR");

    public boolean elegivelParaProcessamento(String tipo) {
        return TIPOS_ELEGIVEIS.contains(tipo);
    }
}
