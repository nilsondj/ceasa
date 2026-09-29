package br.com.fastshop.gan.financeiro.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.financeiro.domain.AlcadaCredito;
import br.com.fastshop.gan.financeiro.domain.LiberacaoCredito;
import br.com.fastshop.gan.financeiro.domain.TituloReceber;
import br.com.fastshop.gan.financeiro.repository.LiberacaoCreditoRepository;
import java.time.LocalDateTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Equivalente a {@code Libera_Credito_Liberar}/{@code LiberarCredito} (`libera_credito.prg:101-343,
 * 770-859`) — efetiva a liberação de um crédito de devolução por alçada. Ver
 * docs-claude/business-rules/07a-contas-receber-liberacao-credito.md.
 *
 * <p><b>Fora de escopo desta primeira versão</b>: kill-switch de manutenção via arquivo
 * ({@code gan.bloq}), dupla autenticação em tela (senha gerencial), integração VTEX (Gift Card) e
 * o envio de e-mail de notificação (`Gera_Net_Mail_Liberacao_credito`) — não fazem parte da regra
 * de negócio central de liberação, são efeitos colaterais de infraestrutura/integração.
 */
@Service
public class LiberacaoCreditoService {

    private final LiberacaoCreditoRepository repository;
    private final CreditoElegibilidadeService elegibilidade;
    private final AlcadaCreditoService alcadaService;

    public LiberacaoCreditoService(LiberacaoCreditoRepository repository, CreditoElegibilidadeService elegibilidade,
                                    AlcadaCreditoService alcadaService) {
        this.repository = repository;
        this.elegibilidade = elegibilidade;
        this.alcadaService = alcadaService;
    }

    /**
     * @throws RegraNegocioException se o título não for elegível a liberação ou o operador não
     *         tiver alçada para a tabela de preço do título — a re-liberação de um crédito já
     *         liberado é permitida sem restrição adicional (mesmo comportamento do legado)
     */
    @Transactional
    public LiberacaoCredito liberar(TituloReceber titulo, AlcadaCredito alcadaOperador, String filialLiberacao,
                                     String usuarioLiberacao, String loginOperador) {
        if (!elegibilidade.isElegivel(titulo) && !isReLiberacao(titulo)) {
            throw new RegraNegocioException("Titulo nao e um credito elegivel para liberacao");
        }
        if (!alcadaService.temAlcadaParaTabela(alcadaOperador, titulo.getTabela())) {
            throw new RegraNegocioException(
                    "Usuario sem alcada para liberacao de credito na tabela " + titulo.getTabela());
        }
        if (!alcadaOperador.permiteFilial(filialLiberacao)) {
            throw new RegraNegocioException("Usuario sem alcada para liberacao na filial " + filialLiberacao);
        }

        // O flush explícito depois do delete é necessário: sem ele, o Hibernate teria margem
        // para ordenar o INSERT (abaixo) antes do DELETE dentro do mesmo flush (ordem padrão de
        // ActionQueue é inserts antes de deletes), colidindo com a unique constraint
        // (empresa+filial+numero_documento+serie) — bug real confirmado por
        // LiberacaoCreditoServiceTest ao simular uma re-liberação de crédito já liberado antes,
        // o caso de uso descrito no Javadoc deste método.
        repository.findByEmpresaAndFilialAndNumeroDocumentoAndSerie(
                        titulo.getEmpresa(), titulo.getFilial(), titulo.getNumeroDocumento(), titulo.getSerie())
                .ifPresent(existente -> {
                    repository.delete(existente);
                    repository.flush();
                });

        LiberacaoCredito liberacao = new LiberacaoCredito();
        liberacao.setEmpresa(titulo.getEmpresa());
        liberacao.setFilial(titulo.getFilial());
        liberacao.setNumeroDocumento(titulo.getNumeroDocumento());
        liberacao.setSerie(titulo.getSerie());
        liberacao.setCodigoCliente(titulo.getCodigoCliente());
        liberacao.setTabela(titulo.getTabela());
        liberacao.setFilialLiberacao(filialLiberacao);
        liberacao.setUsuarioLiberacao(usuarioLiberacao);
        liberacao.setLoginOperador(loginOperador);
        liberacao.setDataLiberacao(LocalDateTime.now());
        liberacao.setValor(titulo.getValor().abs());
        return repository.save(liberacao);
    }

    /** Um título já com liberação existente pode ser re-liberado mesmo sem passar de novo pelo
     *  critério de elegibilidade "a liberar" (`libera_credito.prg:420-424`). */
    private boolean isReLiberacao(TituloReceber titulo) {
        return repository.findByEmpresaAndFilialAndNumeroDocumentoAndSerie(
                titulo.getEmpresa(), titulo.getFilial(), titulo.getNumeroDocumento(), titulo.getSerie()).isPresent();
    }
}
