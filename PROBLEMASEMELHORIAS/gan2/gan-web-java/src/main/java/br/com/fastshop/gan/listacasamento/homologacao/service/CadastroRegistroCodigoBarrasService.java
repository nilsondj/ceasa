package br.com.fastshop.gan.listacasamento.homologacao.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.catalogo.service.CodigoBarrasService;
import br.com.fastshop.gan.listacasamento.homologacao.domain.RegistroCodigoBarras;
import br.com.fastshop.gan.listacasamento.homologacao.repository.RegistroCodigoBarrasRepository;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cadastro manual de código de barras — equivalente a {@code cadcodbar()}
 * (`ganlib2.prg:8002-8279`). Ver
 * docs-claude/business-rules/11c-ficha-homologacao-codigo-barras.md, seção 4.5.
 *
 * <p><b>Correção deliberada (mesma já aplicada em `CodigoBarrasService`, módulo Catálogo)</b>: a
 * geração automática de EAN reaproveita {@link CodigoBarrasService#gerarEanInterno}, que usa o
 * algoritmo EAN-13 correto — nunca o {@code digean()} do legado, com bug de checksum conhecido e
 * documentado no próprio código-fonte (comentário do autor: "a funcao DIGEAN esta errada!").
 */
@Service
public class CadastroRegistroCodigoBarrasService {

    private final RegistroCodigoBarrasRepository repository;
    private final CodigoBarrasService codigoBarrasService;

    public CadastroRegistroCodigoBarrasService(RegistroCodigoBarrasRepository repository,
                                                CodigoBarrasService codigoBarrasService) {
        this.repository = repository;
        this.codigoBarrasService = codigoBarrasService;
    }

    /**
     * @throws RegraNegocioException se o MDM estiver ativo, ou se produto/EAN/EAN Fast Shop já
     *         estiverem cadastrados em outro registro
     */
    @Transactional
    public RegistroCodigoBarras cadastrar(RegistroCodigoBarras novo, boolean mdmAtivo) {
        if (mdmAtivo) {
            throw new RegraNegocioException("MDM ATIVO... Alteracao, Inclusao ou Exclusao somente pelo sistema MDM");
        }
        verificarUnicidade(novo);
        aplicarPrecedenciaCodigoBarraFastShop(novo);
        return repository.save(novo);
    }

    /**
     * @throws RegraNegocioException se o registro já estiver validado ({@code CVALID}) — só pode
     *         ser alterado/excluído enquanto não validado
     */
    public void verificarEditavel(RegistroCodigoBarras registro) {
        if (registro.isValidado()) {
            throw new RegraNegocioException("Registro ja validado, nao pode ser alterado ou excluido diretamente");
        }
    }

    /** Gera um EAN interno Fast Shop com o algoritmo correto (equivalente a {@code gera_ean()} corrigido). */
    public String gerarEanFastShop(long sequencial) {
        return codigoBarrasService.gerarEanInterno(sequencial);
    }

    private void verificarUnicidade(RegistroCodigoBarras novo) {
        verificarNaoConflita(repository.findByCodigoProduto(novo.getCodigoProduto()), novo,
                "Produto ja cadastrado!");
        if (novo.getCodigoBarraComercial() != null) {
            verificarNaoConflita(repository.findByCodigoBarraComercial(novo.getCodigoBarraComercial()), novo,
                    "Codigo de Barras ja utilizado em outro produto!");
        }
        if (novo.getCodigoBarraFastShop() != null) {
            verificarNaoConflita(repository.findByCodigoBarraFastShop(novo.getCodigoBarraFastShop()), novo,
                    "Codigo de Barras Fast Shop ja utilizado em outro produto!");
        }
    }

    private void verificarNaoConflita(Optional<RegistroCodigoBarras> existente, RegistroCodigoBarras novo,
                                       String mensagem) {
        if (existente.isPresent() && !existente.get().getId().equals(novo.getId())) {
            throw new RegraNegocioException(mensagem);
        }
    }

    /**
     * Sempre que {@code CODBARFS} e o EAN informado ({@code CODBAR}) coexistem e divergem, o
     * sistema substitui {@code CODBAR} pelo valor de {@code CODBARFS} —
     * `ganlib2.prg:8118-8120,8228-8230`.
     */
    private void aplicarPrecedenciaCodigoBarraFastShop(RegistroCodigoBarras registro) {
        String fastShop = registro.getCodigoBarraFastShop();
        if (fastShop != null && !fastShop.equals(registro.getCodigoBarraComercial())) {
            registro.setCodigoBarraComercial(fastShop);
        }
    }
}
