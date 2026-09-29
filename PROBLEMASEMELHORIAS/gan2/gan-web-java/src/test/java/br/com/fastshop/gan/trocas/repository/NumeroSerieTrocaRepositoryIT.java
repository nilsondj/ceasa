package br.com.fastshop.gan.trocas.repository;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.cadastros.GanCadastrosApplication;
import br.com.fastshop.gan.cadastros.domain.Empresa;
import br.com.fastshop.gan.cadastros.domain.EmpresaId;
import br.com.fastshop.gan.cadastros.repository.EmpresaRepository;
import br.com.fastshop.gan.trocas.domain.NumeroSerieTroca;
import br.com.fastshop.gan.trocas.domain.SubtipoTroca;
import br.com.fastshop.gan.trocas.domain.TipoFicha;
import br.com.fastshop.gan.trocas.domain.Troca;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Valida {@link NumeroSerieTrocaRepository#existsAtivoEmOutraFicha} — o índice global
 * DCODPRO+DNRSERIE do legado que impede o mesmo número de série de ser capturado em duas fichas
 * abertas ao mesmo tempo (ver Javadoc do repositório), incluindo os dois casos em que a checagem
 * deve deixar passar: mesma ficha, e ficha já finalizada.
 */
@SpringBootTest(classes = GanCadastrosApplication.class)
@Transactional
class NumeroSerieTrocaRepositoryIT {

    @Autowired
    private NumeroSerieTrocaRepository numeroSerieTrocaRepository;

    @Autowired
    private TrocaRepository trocaRepository;

    @Autowired
    private EmpresaRepository empresaRepository;

    private Troca criarTroca(String nfNumero, boolean processoFinalizado) {
        Empresa empresa = empresaRepository.findById(new EmpresaId(4, "40")).orElseGet(() -> {
            Empresa nova = new Empresa();
            nova.setId(new EmpresaId(4, "40"));
            nova.setNome("Filial para teste de número de série");
            return empresaRepository.saveAndFlush(nova);
        });

        Troca troca = new Troca();
        troca.setEmpresa(empresa);
        troca.setNfOrigemNumero(nfNumero);
        troca.setNfOrigemSerie("01");
        troca.setNfOrigemFilial("40");
        troca.setTipo(TipoFicha.TROCA);
        troca.setSubtipo(SubtipoTroca.TROCA_NF_NAO_EXPEDIDA);
        troca.setDataAbertura(LocalDateTime.of(2026, 5, 1, 10, 0));
        troca.setProcessoFinalizado(processoFinalizado);
        return trocaRepository.saveAndFlush(troca);
    }

    private void capturar(Troca troca, String numeroSerie) {
        NumeroSerieTroca captura = new NumeroSerieTroca();
        captura.setTroca(troca);
        captura.setCodigoProduto("000000000001");
        captura.setNumeroSerie(numeroSerie);
        numeroSerieTrocaRepository.saveAndFlush(captura);
    }

    @Test
    void existeAtivoEmOutraFichaQuandoMesmoProdutoESerieEstaEmFichaAbertaDiferente() {
        Troca fichaA = criarTroca("100001", false);
        Troca fichaB = criarTroca("100002", false);
        capturar(fichaA, "SN000001");

        assertThat(numeroSerieTrocaRepository
                .existsAtivoEmOutraFicha("000000000001", "SN000001", fichaB.getId()))
                .isTrue();
    }

    @Test
    void naoConsideraAPropriaFichaComoConflito() {
        Troca ficha = criarTroca("100003", false);
        capturar(ficha, "SN000002");

        assertThat(numeroSerieTrocaRepository
                .existsAtivoEmOutraFicha("000000000001", "SN000002", ficha.getId()))
                .isFalse();
    }

    @Test
    void naoConsideraConflitoQuandoAOutraFichaJaEstaFinalizada() {
        Troca fichaFinalizada = criarTroca("100004", true);
        Troca fichaNova = criarTroca("100005", false);
        capturar(fichaFinalizada, "SN000003");

        assertThat(numeroSerieTrocaRepository
                .existsAtivoEmOutraFicha("000000000001", "SN000003", fichaNova.getId()))
                .isFalse();
    }
}
