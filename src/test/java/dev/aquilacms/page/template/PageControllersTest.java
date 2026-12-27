package dev.aquilacms.page.template;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.pageapp.blocks.FooterData;
import dev.aquilacms.core.AquilaStartupException;
import dev.aquilacms.page.AbstractPage;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ui.Model;

/** Controllers that a site can register but the module has to refuse. */
class PageControllersTest {

    @Test
    void oneClassRegisteredTwiceIsNotToldToRename() {
        assertThatThrownBy(() -> new PageControllers(List.of(new FooterData(), new FooterData())))
                .isInstanceOf(AquilaStartupException.class)
                .hasMessage("The page controller com.example.pageapp.blocks.FooterData is registered as two beans. "
                        + "Remove one of them");
    }

    @Test
    void anonymousClassIsRefused() {
        AquilaPageController anonymous = new AquilaPageController() {
            @Override
            public void prepare(AbstractPage page, Model model) {}
        };

        assertThatThrownBy(() -> new PageControllers(List.of(anonymous)))
                .isInstanceOf(AquilaStartupException.class)
                .hasMessage("Page controller " + anonymous.getClass().getName() + " is an anonymous class, so it has "
                        + "no name to store. Make it a named class");
    }
}
