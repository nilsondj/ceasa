package br.com.fastshop.gan.cadastros.service;

import br.com.fastshop.gan.cadastros.domain.CepEndereco;
import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.cadastros.repository.CepEnderecoRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Busca de endereço por CEP — equivalente a {@code BuscaCEP}/{@code TelaCEP} em
 * {@code ganlib2.prg}/{@code ganlib6.prg}.
 * Ver docs-claude/business-rules/01c-endereco-cep-dne.md.
 *
 * <p><b>Fiel ao legado:</b> "CEP válido" aqui significa apenas "existe na base
 * {@link CepEndereco}" — não há (nem existe no Brasil) um dígito verificador de CEP para
 * validar algoritmicamente. Ver {@link #buscar(String)}.
 *
 * <p><b>Deliberadamente NÃO replicado do legado</b> (ver ressalva 🟡 no índice da Fase 2,
 * módulo Cadastros): a extensão de 2026 (demanda DMND0002095) que criava cidade nova
 * automaticamente via API dos Correios quando o CEP não era encontrado na base local. Essa é
 * uma mudança de comportamento recente cuja adoção no sistema novo precisa ser decidida
 * conscientemente pelo time de negócio — ver
 * {@code gan.cadastro.criar-cidade-automaticamente-via-correios} em application.yml.
 */
@Service
public class CepService {

    private final CepEnderecoRepository repository;
    private final boolean criarCidadeAutomaticamente;

    public CepService(CepEnderecoRepository repository,
                       @Value("${gan.cadastro.criar-cidade-automaticamente-via-correios:false}")
                       boolean criarCidadeAutomaticamente) {
        this.repository = repository;
        this.criarCidadeAutomaticamente = criarCidadeAutomaticamente;
    }

    /**
     * @throws RegraNegocioException se o CEP não existir na base local. No legado, esse era o
     *         ponto onde a extensão de 2026 chamava a API dos Correios — aqui, por padrão,
     *         apenas falha explicitamente (comportamento pré-2026, mais previsível).
     */
    public CepEndereco buscar(String cep) {
        String cepLimpo = cep == null ? "" : cep.replaceAll("\\D", "");
        if (cepLimpo.length() != 8) {
            throw new RegraNegocioException("CEP deve ter 8 dígitos: " + cep);
        }
        return repository.findById(cepLimpo).orElseThrow(() -> {
            if (criarCidadeAutomaticamente) {
                // Ver ressalva na Fase 2: implementar aqui a chamada à API dos Correios e a
                // criação automática de Cidade só depois de confirmação do time de negócio
                // sobre as regras exatas por tipoCEP (1/2/4/5/6) documentadas em 01c.
                throw new UnsupportedOperationException(
                        "Criação automática de cidade via Correios ainda não implementada nesta reescrita "
                        + "— ver docs-claude/business-rules/01c-endereco-cep-dne.md");
            }
            return new RegraNegocioException("CEP não encontrado na base: " + cep);
        });
    }
}
