package br.com.fastshop.gan.catalogo.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.estoque.domain.Produto;
import br.com.fastshop.gan.estoque.repository.ProdutoRepository;
import java.time.LocalDate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ciclo de vida comercial do produto — equivalente às telas {@code CUST2_10}
 * (`gan_23f.prg:4103`, "fora de linha") e {@code alt_old.prg} ("reativa produto substituído"),
 * mais a atualização automática de bloqueio de pedido antecipado do EDI de disponibilidade do
 * fornecedor (`ediimp.prg:412-421`). Ver docs-claude/business-rules/06a-cadastro-produto-mat.md,
 * seção "Ciclo de vida do produto".
 *
 * <p><b>Dois flags de ciclo de vida com origens deliberadamente distintas, preservado do
 * legado</b> (achado 🟡 da Fase 2 — precisa validação de negócio antes de unificar): no GAN,
 * {@code MFLIN} ("fora de linha") é uma decisão comercial local, gravada por esta tela, e
 * {@code M_OLD} ("substituído") tinha origem no cadastro corporativo (MDM) — não são a mesma
 * coisa apesar de ambos impedirem a venda do produto. Esta reescrita replica a distinção
 * ({@link Produto#isForaDeLinha()} vs. {@link Produto#isSubstituido()}), mas não replica a
 * gravação automática via MDM (fora do escopo desta reescrita — ver {@code CadastroProdutoValidator}
 * para o validador de payload MDM, que é uma peça separada e não persiste nada sozinha).
 *
 * <p><b>Deliberadamente fora desta primeira versão:</b> o efeito colateral do legado de, ao
 * marcar um <em>serviço</em> como fora de linha, excluir imediatamente suas linhas de preço em
 * {@code FTABPR} (`gan_23f.prg:4356-4389`) — depende do módulo Preços/Tabela de Venda, ainda
 * não implementado nesta reescrita.
 */
@Service
public class CicloVidaProdutoService {

    private final ProdutoRepository produtoRepository;

    public CicloVidaProdutoService(ProdutoRepository produtoRepository) {
        this.produtoRepository = produtoRepository;
    }

    /**
     * Equivalente à tecla INS de {@code CUST2_10} — marca o produto como fora de linha, com
     * substituto opcional.
     *
     * @throws RegraNegocioException se o produto já estiver fora de linha com substituto
     *         definido ("Produto ja incluso na lista de fora de linha.", `gan_23f.prg:4278-4281`)
     */
    @Transactional
    public Produto marcarForaDeLinha(Produto produto, String skuProdutoSubstituto) {
        if (produto.isForaDeLinha() && produto.getSkuProdutoSubstituto() != null) {
            throw new RegraNegocioException("Produto ja incluso na lista de fora de linha.");
        }
        produto.setForaDeLinha(true);
        produto.setDataForaDeLinha(LocalDate.now());
        produto.setSkuProdutoSubstituto(skuProdutoSubstituto);
        return produtoRepository.save(produto);
    }

    /** Equivalente à tecla DEL de {@code CUST2_10} sobre produto — reverte "fora de linha".
     *  Não altera {@link Produto#isSubstituido()} (mesmo comportamento do legado). */
    @Transactional
    public Produto reverterForaDeLinha(Produto produto) {
        produto.setForaDeLinha(false);
        produto.setDataForaDeLinha(null);
        produto.setSkuProdutoSubstituto(null);
        return produtoRepository.save(produto);
    }

    /**
     * Equivalente a {@code alt_old.prg} — reativa um produto marcado como substituído
     * ({@code M_OLD}). Não altera {@link Produto#isForaDeLinha()} nem
     * {@link Produto#getSkuProdutoSubstituto()} — mesmo comportamento do legado (o produto
     * pode continuar aparecendo como fora de linha por causa desses outros dois campos).
     *
     * @throws RegraNegocioException se o produto já não estiver marcado como substituído
     *         ("Produto ja esta' ativo !", `alt_old.prg:39-42`)
     */
    @Transactional
    public Produto reativarSubstituido(Produto produto) {
        if (!produto.isSubstituido()) {
            throw new RegraNegocioException("Produto ja esta' ativo !");
        }
        produto.setSubstituido(false);
        return produtoRepository.save(produto);
    }

    /**
     * Equivalente à regra de {@code ediimp.prg:412-421} — liga/desliga o bloqueio de pedido
     * antecipado a partir do status de disponibilidade reportado pelo fornecedor via EDI.
     * Idempotente por natureza (só grava se o valor efetivamente mudou), replicando o
     * comentário do legado {@code "// so altera o status se foi alterado"}.
     *
     * @param statusDisponibilidadeFornecedor código bruto reportado pelo EDI do fornecedor —
     *        {@code == 2} liga o bloqueio, qualquer outro valor desliga (significado exato dos
     *        demais códigos não confirmado na Fase 2 — ver
     *        docs-claude/business-rules/06a-cadastro-produto-mat.md, ponto de validação humana 1)
     */
    @Transactional
    public Produto atualizarBloqueioPedidoAntecipado(Produto produto, int statusDisponibilidadeFornecedor) {
        boolean novoBloqueio = statusDisponibilidadeFornecedor == 2;
        if (produto.isBloqueioPedidoAntecipado() != novoBloqueio) {
            produto.setBloqueioPedidoAntecipado(novoBloqueio);
            return produtoRepository.save(produto);
        }
        return produto;
    }
}
