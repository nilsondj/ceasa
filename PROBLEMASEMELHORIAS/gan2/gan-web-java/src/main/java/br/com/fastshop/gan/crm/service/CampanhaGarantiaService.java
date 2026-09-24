package br.com.fastshop.gan.crm.service;

import br.com.fastshop.gan.crm.domain.CampanhaGarantia;
import br.com.fastshop.gan.crm.domain.StatusCampanhaGarantia;
import br.com.fastshop.gan.crm.repository.CampanhaGarantiaRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Campanha de marketing vinculada a certificado de garantia/serviço estendido — equivalente a
 * {@code GravaGY()} (`ganlib3.prg:2324-2470`) e {@code sCheckVigencia()}
 * (`interpartner.prg:288-314`). Ver
 * docs-claude/business-rules/10c-crm-correios-normativos-diversos.md, seção 4.
 *
 * <p><b>Fora de escopo desta primeira versão</b>: o corpo de {@code RateioCredito()}
 * (`caixa_lib.prg:27055-27062`, cálculo pro-rata do crédito de devolução de serviço "Y" a partir
 * das datas de vigência da campanha) não foi lido pela Fase 2 — apenas a assinatura da chamada e
 * o percentual fixo {@code 0.8537} são conhecidos. Não implementado aqui para não fabricar uma
 * fórmula sem fonte confirmada; ver decisão de design no README.
 */
@Service
public class CampanhaGarantiaService {

    /** Tipos de documento aceitos para efetivar uma campanha — {@code ganlib3.prg:2404-2421}. */
    private static final Set<String> TIPOS_DOCUMENTO_ELEGIVEIS = Set.of("VM", "RM");

    /** {@code GNF=999999} — venda "sem NF" (cortesia/demo), também elegível. */
    private static final String NOTA_FISCAL_VENDA_SEM_NOTA = "999999";

    private final CampanhaGarantiaRepository repository;

    public CampanhaGarantiaService(CampanhaGarantiaRepository repository) {
        this.repository = repository;
    }

    /**
     * Equivalente à regra de inclusão de {@code GravaGY()} (`ganlib3.prg:2404-2421`): um novo
     * registro só é gravado se o status é {@link StatusCampanhaGarantia#VENDA_EFETIVADA} e a nota
     * fiscal correspondente é do tipo {@code "VM"}/{@code "RM"} (ou é uma venda sem NF).
     */
    public boolean deveGerarRegistro(StatusCampanhaGarantia status, String tipoDocumento) {
        if (status != StatusCampanhaGarantia.VENDA_EFETIVADA) {
            return false;
        }
        return TIPOS_DOCUMENTO_ELEGIVEIS.contains(tipoDocumento) || NOTA_FISCAL_VENDA_SEM_NOTA.equals(tipoDocumento);
    }

    /**
     * Grava (inclusão ou mudança de status) e sempre zera {@link CampanhaGarantia#getDataHoraEnvio()}
     * — equivalente a `ganlib3.prg:2469-2470`, que força o reenvio à Inter Partner na próxima
     * rodada de {@code interpartner.prg} sempre que qualquer alteração de status ocorre,
     * inclusive um futuro cancelamento.
     */
    @Transactional
    public CampanhaGarantia registrar(CampanhaGarantia campanha) {
        campanha.setDataHoraEnvio(null);
        return repository.save(campanha);
    }

    /**
     * Equivalente a {@code sCheckVigencia()} (`interpartner.prg:288-314`) — expira
     * automaticamente campanhas {@link StatusCampanhaGarantia#VENDA_EFETIVADA} cuja vigência já
     * terminou, marcando-as como {@link StatusCampanhaGarantia#DEVOLUCAO_CANCELAMENTO} e forçando
     * reenvio (mesmo efeito de {@link #registrar}) — uma campanha enviada como "ativa" é
     * reenviada como "cancelada" automaticamente ao vencer, sem ação humana.
     *
     * @return as campanhas expiradas nesta chamada
     */
    @Transactional
    public List<CampanhaGarantia> expirarPorVigencia(LocalDate hoje) {
        List<CampanhaGarantia> vencidas = repository.findByStatusAndDataTerminoLessThanEqual(
                StatusCampanhaGarantia.VENDA_EFETIVADA, hoje);
        for (CampanhaGarantia campanha : vencidas) {
            campanha.setStatus(StatusCampanhaGarantia.DEVOLUCAO_CANCELAMENTO);
            campanha.setDataHoraEnvio(null);
        }
        repository.saveAll(vencidas);
        return vencidas;
    }
}
