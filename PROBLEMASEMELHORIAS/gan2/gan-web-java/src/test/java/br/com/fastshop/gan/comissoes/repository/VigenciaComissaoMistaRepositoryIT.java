package br.com.fastshop.gan.comissoes.repository;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.cadastros.GanCadastrosApplication;
import br.com.fastshop.gan.comissoes.domain.VigenciaComissaoMista;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Valida {@link VigenciaComissaoMistaRepository#buscarVigentesEm} — em particular a ordenação
 * "mais recente primeiro" (quem chama pega o {@code Pageable} de 1 elemento) e a vigência em
 * aberto ({@code dataFim == null}), os dois comportamentos que um teste de unidade da fórmula em
 * si (que recebe a vigência já resolvida) não exercita.
 */
@SpringBootTest(classes = GanCadastrosApplication.class)
@Transactional
class VigenciaComissaoMistaRepositoryIT {

    @Autowired
    private VigenciaComissaoMistaRepository vigenciaComissaoMistaRepository;

    private VigenciaComissaoMista criar(LocalDate inicio, LocalDate fim, String percentualProduto) {
        VigenciaComissaoMista vigencia = new VigenciaComissaoMista();
        vigencia.setDataInicio(inicio);
        vigencia.setDataFim(fim);
        vigencia.setPercentualAcessorio(BigDecimal.ONE);
        vigencia.setPercentualProduto(new BigDecimal(percentualProduto));
        vigencia.setPercentualServico(BigDecimal.ONE);
        vigencia.setPercentualHabilitacao(BigDecimal.ONE);
        vigencia.setPercentualExcedenteTeto(BigDecimal.ONE);
        return vigenciaComissaoMistaRepository.saveAndFlush(vigencia);
    }

    @Test
    void buscarVigentesEmRetornaAMaisRecenteEntreVariasQueCobremADataMasIgnoraEncerradas() {
        criar(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 12, 31), "1.0000");
        criar(LocalDate.of(2026, 1, 1), null, "2.0000");
        criar(LocalDate.of(2026, 6, 1), null, "3.0000");

        var vigentes = vigenciaComissaoMistaRepository
                .buscarVigentesEm(LocalDate.of(2026, 7, 1), PageRequest.of(0, 1));

        assertThat(vigentes).hasSize(1);
        assertThat(vigentes.get(0).getPercentualProduto()).isEqualByComparingTo("3.0000");
    }

    @Test
    void buscarVigentesEmNaoRetornaVigenciaFuturaNemJaEncerrada() {
        criar(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 12, 31), "1.0000");
        criar(LocalDate.of(2027, 1, 1), null, "4.0000");

        assertThat(vigenciaComissaoMistaRepository
                .buscarVigentesEm(LocalDate.of(2026, 6, 1), PageRequest.of(0, 1)))
                .isEmpty();
    }
}
