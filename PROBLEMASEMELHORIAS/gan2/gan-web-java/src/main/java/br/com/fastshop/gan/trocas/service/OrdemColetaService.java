package br.com.fastshop.gan.trocas.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.trocas.domain.OrdemColeta;
import br.com.fastshop.gan.trocas.domain.StatusFicha;
import br.com.fastshop.gan.trocas.domain.Troca;
import br.com.fastshop.gan.trocas.repository.OrdemColetaRepository;
import br.com.fastshop.gan.trocas.repository.TrocaRepository;
import java.time.LocalDateTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Geração e cancelamento de Ordem de Retirada de Mercadoria (ORM) — equivalente a
 * {@code gera_orm()} (`trocas.prg:1427-1667`) e {@code cancela_orm.prg`}. Ver
 * docs-claude/business-rules/04a-nucleo-fluxo-trocas.md ("Geração de ORM", "Cancelamento de
 * ficha / ORM").
 *
 * <p>Escopo desta primeira versão: não replica a localização automática da NF "R4" real
 * (`ganlib2.prg`) nem a emissão da NF "S2"/estorno fiscal do cancelamento — ambos dependem do
 * módulo Fiscal Saída, ainda não implementado nesta reescrita. O chamador é responsável por
 * confirmar, fora deste serviço, que existe uma NF de movimentação válida antes de gerar a
 * ORM (equivalente ao bloqueio "Nao foi possivel gerar ORM, pois nao encontrei a NF R4" do
 * legado, trocas.prg:1662).
 */
@Service
public class OrdemColetaService {

    private final OrdemColetaRepository ordemColetaRepository;
    private final TrocaRepository trocaRepository;

    public OrdemColetaService(OrdemColetaRepository ordemColetaRepository, TrocaRepository trocaRepository) {
        this.ordemColetaRepository = ordemColetaRepository;
        this.trocaRepository = trocaRepository;
    }

    @Transactional
    public OrdemColeta gerar(Troca troca, String cliente, String enderecoColeta, String transportadora,
                              boolean frotaPropria) {
        if (!troca.getSubtipo().comColeta()) {
            throw new RegraNegocioException("Ficha não é de um subtipo com coleta — não gera ordem de retirada");
        }
        if (troca.getStatus() == StatusFicha.BLOQUEADA) {
            throw new RegraNegocioException("Ficha bloqueada não pode gerar ordem de coleta");
        }
        if (troca.isProcessoFinalizado()) {
            throw new RegraNegocioException("Ficha informada já está efetivada!");
        }
        if (enderecoColeta == null || enderecoColeta.isBlank()) {
            // Equivalente ao bloqueio de enderEnt() com nSeqEnder==0 (trocas.prg:11236) — sem
            // endereço de coleta cadastrado, o processo não avança.
            throw new RegraNegocioException("Cliente sem endereço de coleta cadastrado");
        }

        OrdemColeta ordem = new OrdemColeta();
        ordem.setTroca(troca);
        ordem.setCliente(cliente);
        ordem.setEnderecoColeta(enderecoColeta);
        ordem.setTransportadora(transportadora);
        ordem.setFrotaPropria(frotaPropria);
        ordem.setDataGeracao(LocalDateTime.now());
        OrdemColeta salva = ordemColetaRepository.save(ordem);

        troca.setStatus(StatusFicha.AGUARDANDO_COLETA);
        troca.setDataUltimaAlteracao(LocalDateTime.now());
        trocaRepository.save(troca);

        return salva;
    }

    /**
     * Equivalente a {@code cancela_orm.prg} — cancela a ORM e devolve a ficha para
     * {@link StatusFicha#LIBERADA} (não finalizada).
     *
     * <p><b>Mudança deliberada em relação ao legado</b> (ver achado 🟡 da Fase 2, mudança de
     * 24/09/2025 em {@code cancela_orm.prg:111-119}): quando a ficha associada não existe
     * mais, o legado passou a criar uma ficha "órfã" automaticamente para permitir seguir com
     * o cancelamento. Este comportamento é um paliativo, não uma regra de negócio, e não é
     * replicado aqui — se {@code orm.getTroca()} for nula, a operação falha explicitamente em
     * vez de fabricar um registro vazio.
     */
    @Transactional
    public void cancelar(OrdemColeta ordem, String usuario) {
        if (ordem.isCancelada()) {
            throw new RegraNegocioException("Ordem de coleta já está cancelada");
        }
        Troca troca = ordem.getTroca();
        if (troca == null) {
            throw new RegraNegocioException("Ordem de coleta sem ficha associada — operação recusada "
                    + "(o legado criava uma ficha \"órfã\" automaticamente neste caso; esta reescrita não replica "
                    + "esse paliativo, ver TaxaAdministrativaService/OrdemColetaService, Javadoc)");
        }
        if (troca.isProcessoFinalizado()) {
            throw new RegraNegocioException("Ficha informada já está efetivada!");
        }

        ordem.setCancelada(true);
        ordem.setUsuarioCancelamento(usuario);
        ordem.setDataCancelamento(LocalDateTime.now());
        ordemColetaRepository.save(ordem);

        troca.setStatus(StatusFicha.LIBERADA);
        troca.setDataUltimaAlteracao(LocalDateTime.now());
        trocaRepository.save(troca);
    }

    /**
     * Busca e cancela na mesma transação — {@link #cancelar} acessa {@code ordem.getTroca()}, uma
     * associação {@code @ManyToOne(fetch = LAZY)}; se a busca da ordem rodar numa transação
     * separada do cancelamento (como acontecia em {@code OrdemColetaController.cancelar} antes
     * desta correção), a entidade chega desanexada e o Hibernate lança
     * {@code LazyInitializationException} — bug real confirmado por auditoria dedicada, mesmo
     * padrão já corrigido em {@code ReservaEstoqueService#liberarPorId}.
     */
    @Transactional
    public OrdemColeta cancelarPorId(Long ordemId, String usuario) {
        OrdemColeta ordem = ordemColetaRepository.findById(ordemId)
                .orElseThrow(() -> new RegraNegocioException("Ordem de coleta não encontrada: " + ordemId));
        cancelar(ordem, usuario);
        return ordem;
    }
}
