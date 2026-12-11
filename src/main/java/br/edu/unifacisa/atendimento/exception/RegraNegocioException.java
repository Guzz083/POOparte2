package br.edu.unifacisa.atendimento.exception;

/**
 * Lançada quando uma regra de negócio é violada (RN03 a RN06, e-mail repetido...).
 * A mensagem é sempre em português e pode ser mostrada direto ao usuário (RN08).
 *
 * É uma exceção não verificada (RuntimeException) porque a interface Dao&lt;T&gt;
 * não declara "throws" nos métodos.
 */
public class RegraNegocioException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public RegraNegocioException(String mensagem) {
        super(mensagem);
    }
}
