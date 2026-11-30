package namesandaddresses;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Rekisteröi sieppaajan (interceptor), joka nollaa kyselylaskurin jokaisen
 * pyynnön alussa ja siivoaa ThreadLocalin pyynnön lopussa.
 *
 * HandlerInterceptor on Springin vastine välikerrokselle (middleware):
 * Express app.use(...), FastAPI @app.middleware, Go func(http.Handler)
 * http.Handler, Ring wrap-*-funktio.
 */
@Configuration
public class WebConfiguration implements WebMvcConfigurer {

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) {
                QueryCounter.reset();
                return true; // jatketaan kontrolleriin
            }

            @Override
            public void afterCompletion(HttpServletRequest req, HttpServletResponse res,
                                        Object handler, Exception ex) {
                QueryCounter.reset(); // säikeet kierrätetään (thread pool)
            }
        });
    }
}
