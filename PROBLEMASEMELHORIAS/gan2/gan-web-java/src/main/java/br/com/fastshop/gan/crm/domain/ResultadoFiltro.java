package br.com.fastshop.gan.crm.domain;

/**
 * @param incluir       {@code true} se o registro deve entrar no CSV de saída da extração
 * @param motivoDescarte texto do motivo de descarte, equivalente ao que {@code GravaDescarte()}
 *                        gravaria no log — sempre preenchido quando {@code incluir=false}. Ver
 *                        correção do "Bug 6" (log de descarte ausente no passe extra do tipo
 *                        {@code F}) na Javadoc de {@code FiltroExtracaoService}.
 */
public record ResultadoFiltro(boolean incluir, String motivoDescarte) {

    public static ResultadoFiltro incluido() {
        return new ResultadoFiltro(true, null);
    }

    public static ResultadoFiltro descartado(String motivo) {
        return new ResultadoFiltro(false, motivo);
    }
}
