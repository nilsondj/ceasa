package br.com.fastshop.gan.fiscalentrada.service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Service;

/**
 * Prazo de 45 dias ("art. 452", citação de norma/regulamento interno da empresa, não
 * necessariamente lei) para devolução de venda — equivalente ao bloco de {@code EST7_1B}
 * (`gan_1.prg:17766-17796`). Usuários na lista de exceção (recebida aqui já resolvida pelo
 * chamador, mesmo padrão de {@code PrazoCancelamentoService#podeIgnorarPrazo}) ganham a opção
 * adicional de zerar a alíquota de ICMS na devolução fora do prazo. Ver
 * docs-claude/business-rules/09a-notas-fiscais-entrada.md, seção 3.1, achado #6.
 */
@Service
public class PrazoDevolucaoVendaService {

    private static final int PRAZO_DIAS = 45;

    private boolean prazoBrutoExcedido(LocalDate dataDocumentoVenda, LocalDate hoje) {
        return ChronoUnit.DAYS.between(dataDocumentoVenda, hoje) > PRAZO_DIAS;
    }

    public boolean prazoExcedido(LocalDate dataDocumentoVenda, LocalDate hoje, boolean usuarioNaListaDeExcecao) {
        return prazoBrutoExcedido(dataDocumentoVenda, hoje) && !usuarioNaListaDeExcecao;
    }

    /** {@code "Excedeu 45d.(art.452), Considero Aliq.Icm==0 (Sim/Nao)"} — só oferecido ao usuário de exceção. */
    public boolean podeZerarIcmsForaDoPrazo(LocalDate dataDocumentoVenda, LocalDate hoje, boolean usuarioNaListaDeExcecao) {
        return prazoBrutoExcedido(dataDocumentoVenda, hoje) && usuarioNaListaDeExcecao;
    }
}
