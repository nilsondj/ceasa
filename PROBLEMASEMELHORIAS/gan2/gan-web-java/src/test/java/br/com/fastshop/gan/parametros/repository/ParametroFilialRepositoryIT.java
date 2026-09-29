package br.com.fastshop.gan.parametros.repository;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.cadastros.GanCadastrosApplication;
import br.com.fastshop.gan.parametros.domain.ParametroFilial;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Valida {@link ParametroFilialRepository}, em especial {@code buscarComLock} — o lock pessimista
 * de linha que substitui o {@code RLock()} legado (ver Javadoc do repositório).
 */
@SpringBootTest(classes = GanCadastrosApplication.class)
@Transactional
class ParametroFilialRepositoryIT {

    @Autowired
    private ParametroFilialRepository parametroFilialRepository;

    @Test
    void buscarComLockEFindByEmpresaAndFilialEncontramOMesmoRegistro() {
        ParametroFilial parametro = new ParametroFilial();
        parametro.setEmpresa(1);
        parametro.setFilial("14");
        parametro.setPnf(100L);
        parametro.setPserie("1");
        parametro.setPserienfe("1");
        parametroFilialRepository.saveAndFlush(parametro);

        assertThat(parametroFilialRepository.findByEmpresaAndFilial(1, "14"))
                .hasValueSatisfying(encontrado -> assertThat(encontrado.getPnf()).isEqualTo(100L));
        assertThat(parametroFilialRepository.buscarComLock(1, "14"))
                .hasValueSatisfying(encontrado -> assertThat(encontrado.getPnf()).isEqualTo(100L));
        assertThat(parametroFilialRepository.buscarComLock(1, "99")).isEmpty();
    }
}
