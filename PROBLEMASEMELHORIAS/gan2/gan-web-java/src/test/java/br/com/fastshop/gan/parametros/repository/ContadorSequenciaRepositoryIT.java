package br.com.fastshop.gan.parametros.repository;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.cadastros.GanCadastrosApplication;
import br.com.fastshop.gan.parametros.domain.ContadorSequencia;
import br.com.fastshop.gan.parametros.domain.TipoDocumentoId;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Valida {@link ContadorSequenciaRepository} — em particular que {@code buscarComLock} (usada por
 * {@code GeradorIdService} como substituto de {@code NEXTVAL} do Oracle, ver Javadoc da entidade)
 * é uma query JPQL válida sob {@code PESSIMISTIC_WRITE}, o que só uma execução real contra o banco
 * confirma — um teste de unidade não passa pelo tradutor JPQL→SQL do Hibernate.
 */
@SpringBootTest(classes = GanCadastrosApplication.class)
@Transactional
class ContadorSequenciaRepositoryIT {

    @Autowired
    private ContadorSequenciaRepository contadorSequenciaRepository;

    @Test
    void buscarComLockEFindByTipoAndFilialEncontramOMesmoRegistro() {
        ContadorSequencia contador = new ContadorSequencia(TipoDocumentoId.NOTAFISCAL, "14");
        contador.setValor(41L);
        contadorSequenciaRepository.saveAndFlush(contador);

        assertThat(contadorSequenciaRepository.findByTipoAndFilial(TipoDocumentoId.NOTAFISCAL, "14"))
                .hasValueSatisfying(encontrado -> assertThat(encontrado.getValor()).isEqualTo(41L));
        assertThat(contadorSequenciaRepository.buscarComLock(TipoDocumentoId.NOTAFISCAL, "14"))
                .hasValueSatisfying(encontrado -> assertThat(encontrado.getValor()).isEqualTo(41L));
        assertThat(contadorSequenciaRepository.buscarComLock(TipoDocumentoId.NOTAFISCAL, "99")).isEmpty();
    }

    @Test
    void tipoEFilialSaoIndependentesNaBusca() {
        contadorSequenciaRepository.saveAndFlush(new ContadorSequencia(TipoDocumentoId.DOCINT, "14"));
        contadorSequenciaRepository.saveAndFlush(new ContadorSequencia(TipoDocumentoId.NOTAFISCAL, "20"));

        assertThat(contadorSequenciaRepository.findByTipoAndFilial(TipoDocumentoId.NOTAFISCAL, "14")).isEmpty();
        assertThat(contadorSequenciaRepository.findByTipoAndFilial(TipoDocumentoId.DOCINT, "14")).isPresent();
        assertThat(contadorSequenciaRepository.findByTipoAndFilial(TipoDocumentoId.NOTAFISCAL, "20")).isPresent();
    }
}
