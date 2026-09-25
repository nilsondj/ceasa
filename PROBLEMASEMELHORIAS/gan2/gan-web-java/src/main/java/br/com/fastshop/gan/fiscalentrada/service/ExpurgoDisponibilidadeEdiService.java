package br.com.fastshop.gan.fiscalentrada.service;

import java.time.LocalDate;
import org.springframework.stereotype.Service;

/**
 * Equivalente ao expurgo de {@code EDIDISP} de {@code ediimp.prg:198-212} — um registro só é
 * removido quando **as duas** datas estão velhas (mais de 30 dias), não quando qualquer uma
 * delas está. Ver docs-claude/business-rules/09c-edi-reposicao-automatica.md, seção "Efeitos
 * colaterais automáticos da importação", item "Expurgo".
 *
 * <p><b>Achado de validação humana não resolvido</b>: a Fase 2 marca como ponto a confirmar se o
 * {@code E} (não {@code OU}) é proposital — evita apagar um registro com negociação futura mesmo
 * que a validade técnica tenha expirado — ou deveria ser {@code OU}. Replicado literalmente.
 */
@Service
public class ExpurgoDisponibilidadeEdiService {

    private static final int DIAS_RETENCAO = 30;

    public boolean elegivelParaExpurgo(LocalDate dataValidade, LocalDate dataNegociada, LocalDate hoje) {
        LocalDate limite = hoje.minusDays(DIAS_RETENCAO);
        return dataValidade.isBefore(limite) && dataNegociada.isBefore(limite);
    }
}
