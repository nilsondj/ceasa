package br.com.fastshop.gan.parametros.celular.service;

import br.com.fastshop.gan.parametros.celular.domain.ComissaoHabilitacaoCelular;
import br.com.fastshop.gan.parametros.celular.domain.PlanoCelular;
import br.com.fastshop.gan.parametros.celular.domain.PrecoCelular;
import br.com.fastshop.gan.parametros.celular.repository.ComissaoHabilitacaoCelularRepository;
import br.com.fastshop.gan.parametros.celular.repository.PlanoCelularRepository;
import br.com.fastshop.gan.parametros.celular.repository.PrecoCelularRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Desativação em cascata de um plano de celular — equivalente a {@code DesativarPlano()}
 * (`imp_celular.prg:353-425`), disparada quando um plano é reimportado com
 * {@code PLANO_ATIVO="N"}. Ver docs-claude/business-rules/08b-tabela-preco-celular.md, seção
 * "DesativarPlano() — desativação em cascata".
 *
 * <p><b>Simplificação deliberada</b>: o legado descreve a desativação de {@code FCOMCEL} e a
 * exclusão física condicional como dois passos textualmente sequenciais sobre o mesmo critério
 * ({@code EATIVO="S"}), o que é ambíguo lido literalmente (o passo de exclusão não encontraria
 * mais nada ativo após o passo anterior já ter desativado tudo). Esta reescrita implementa a
 * **regra de negócio documentada** diretamente — um plano sem nenhum histórico de preço em {@link
 * PrecoCelular} é considerado "nunca usado" e tem {@link ComissaoHabilitacaoCelular}/{@link
 * PlanoCelular} excluídos fisicamente; um plano com histórico é apenas desativado, preservando
 * {@code FTABCEL}/{@code FCOMCEL} como histórico.
 */
@Service
public class DesativarPlanoService {

    private final PrecoCelularRepository precoCelularRepository;
    private final ComissaoHabilitacaoCelularRepository comissaoHabilitacaoCelularRepository;
    private final PlanoCelularRepository planoCelularRepository;

    public DesativarPlanoService(PrecoCelularRepository precoCelularRepository,
                                  ComissaoHabilitacaoCelularRepository comissaoHabilitacaoCelularRepository,
                                  PlanoCelularRepository planoCelularRepository) {
        this.precoCelularRepository = precoCelularRepository;
        this.comissaoHabilitacaoCelularRepository = comissaoHabilitacaoCelularRepository;
        this.planoCelularRepository = planoCelularRepository;
    }

    @Transactional
    public void desativar(String operadora, String tipoPlanoOperadora) {
        LocalDate hoje = LocalDate.now();
        List<PrecoCelular> precos = precoCelularRepository
                .findByChaveOperadoraAndChaveTipoPlanoOperadora(operadora, tipoPlanoOperadora);
        boolean temHistoricoDePreco = !precos.isEmpty();
        for (PrecoCelular preco : precos) {
            if (preco.isAtivo()) {
                preco.setAtivo(false);
                preco.setDataFim(hoje);
                precoCelularRepository.save(preco);
            }
        }

        List<ComissaoHabilitacaoCelular> comissoes = comissaoHabilitacaoCelularRepository
                .findByOperadoraAndTipoPlanoOperadoraAndAtivoTrue(operadora, tipoPlanoOperadora);
        if (temHistoricoDePreco) {
            LocalDateTime agora = LocalDateTime.now();
            for (ComissaoHabilitacaoCelular comissao : comissoes) {
                comissao.setAtivo(false);
                comissao.setDataFim(hoje);
                comissao.setHoraFim(agora.toLocalTime());
                comissaoHabilitacaoCelularRepository.save(comissao);
            }
        } else {
            comissaoHabilitacaoCelularRepository.deleteAll(comissoes);
            planoCelularRepository.deleteById(new PlanoCelular.Chave(operadora, tipoPlanoOperadora));
        }
    }
}
