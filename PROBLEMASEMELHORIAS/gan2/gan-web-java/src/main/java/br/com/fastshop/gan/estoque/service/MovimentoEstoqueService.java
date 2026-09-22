package br.com.fastshop.gan.estoque.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.estoque.domain.Estoque;
import br.com.fastshop.gan.estoque.domain.MovimentoEstoque;
import br.com.fastshop.gan.estoque.domain.TipoMovimento;
import br.com.fastshop.gan.estoque.repository.EstoqueRepository;
import br.com.fastshop.gan.estoque.repository.MovimentoEstoqueRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Motor central de movimentação de estoque — equivalente a {@code ATUAL_STOCK()}
 * (`ganlib1.prg:4083-4546`), a função da qual "praticamente toda escrita física de estoque"
 * passava no legado.
 * Ver docs-claude/business-rules/03a-movimentacao-fisica-estoque.md (achado 🔴 "função central
 * de estoque com default perigoso") e 03-estoque-indice.md.
 *
 * <p><b>Correção deliberada do achado 🔴 da Fase 2:</b> no legado, {@code MFUNC} (tipo de
 * movimento) vinha de {@code ECADMOV.TFUNC} e, se viesse vazio, o código assumia
 * silenciosamente {@code "S"} (saída) — uma falha de configuração podia debitar estoque por
 * engano em vez de falhar visivelmente. Aqui {@link TipoMovimento} é um parâmetro obrigatório
 * (enum, não string) e {@link #aplicarMovimento} lança exceção explícita se vier nulo — nunca
 * assume um tipo por default.
 */
@Service
public class MovimentoEstoqueService {

    private final EstoqueRepository estoqueRepository;
    private final MovimentoEstoqueRepository movimentoRepository;
    private final CustoMedioService custoMedioService;
    private final boolean permitirEstoqueNegativo;

    public MovimentoEstoqueService(EstoqueRepository estoqueRepository,
                                    MovimentoEstoqueRepository movimentoRepository,
                                    CustoMedioService custoMedioService,
                                    @Value("${gan.estoque.permitir-saldo-negativo:false}")
                                    boolean permitirEstoqueNegativo) {
        this.estoqueRepository = estoqueRepository;
        this.movimentoRepository = movimentoRepository;
        this.custoMedioService = custoMedioService;
        this.permitirEstoqueNegativo = permitirEstoqueNegativo;
    }

    /**
     * Aplica um movimento de estoque: atualiza {@link Estoque#getQuantidadeAtual()} (e o custo
     * médio, se for {@link TipoMovimento#ENTRADA}) e grava o lançamento imutável em
     * {@link MovimentoEstoque}.
     *
     * @throws RegraNegocioException se {@code tipo} for nulo, se {@code quantidade} não for
     *         positiva, ou se o movimento resultar em saldo negativo e
     *         {@code gan.estoque.permitir-saldo-negativo} não estiver habilitado (padrão: não
     *         permitido — ver nota sobre {@code VerificaEstoqueNegativo} no legado, cujo
     *         comportamento exato de bloqueio-vs-auditoria não foi confirmado na Fase 2).
     */
    @Transactional
    public MovimentoEstoque aplicarMovimento(Estoque estoque, TipoMovimento tipo, BigDecimal quantidade,
                                              BigDecimal custoUnitario, String documentoReferencia,
                                              String usuario) {
        if (tipo == null) {
            throw new RegraNegocioException(
                    "Tipo de movimento é obrigatório — não há valor default (ver achado 🔴 da Fase 2 "
                    + "sobre ATUAL_STOCK assumir 'saída' silenciosamente no legado; este comportamento "
                    + "foi deliberadamente não replicado)");
        }
        if (quantidade == null || quantidade.compareTo(BigDecimal.ZERO) <= 0) {
            throw new RegraNegocioException("Quantidade do movimento deve ser positiva");
        }

        BigDecimal delta = tipo.incrementaSaldo() ? quantidade : quantidade.negate();
        BigDecimal novoSaldo = estoque.getQuantidadeAtual().add(delta);

        if (novoSaldo.compareTo(BigDecimal.ZERO) < 0 && !permitirEstoqueNegativo) {
            throw new RegraNegocioException(
                    "Movimento resultaria em saldo negativo (" + novoSaldo + ") para o produto "
                    + estoque.getProduto().getId().getSku() + " na filial "
                    + estoque.getEmpresa().getId().getFilial());
        }

        if (tipo.afetaCustoMedio()) {
            if (custoUnitario == null) {
                throw new RegraNegocioException("Custo unitário é obrigatório para movimento de entrada");
            }
            BigDecimal novoCustoMedio = custoMedioService.calcularNovoCustoMedio(
                    estoque.getCustoMedio(), estoque.getQuantidadeAtual(), custoUnitario, quantidade);
            estoque.setCustoMedio(novoCustoMedio);
        }

        estoque.setQuantidadeAtual(novoSaldo);
        estoque.setDataUltimaAtualizacao(LocalDateTime.now());
        estoqueRepository.save(estoque);

        MovimentoEstoque movimento = new MovimentoEstoque();
        movimento.setEstoque(estoque);
        movimento.setTipo(tipo);
        movimento.setQuantidade(quantidade);
        movimento.setCustoUnitario(custoUnitario);
        movimento.setDataMovimento(LocalDateTime.now());
        movimento.setDocumentoReferencia(documentoReferencia);
        movimento.setUsuario(usuario);

        return movimentoRepository.save(movimento);
    }
}
