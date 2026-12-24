<?php

use PHPUnit\Framework\TestCase;
use Twig\Environment;

class TwigTest extends TestCase
{
    private Environment $twig;

    protected function setUp(): void
    {
        $this->twig = $GLOBALS['twig'];
    }

    /** NFA-01 */
    public function testGibtWerteAlsTextAus(): void
    {
        self::assertSame('&lt;b&gt;', $this->twig->createTemplate('{{ wert }}')->render(['wert' => '<b>']));
        self::assertFalse($this->twig->isDebug());
    }

    public function testAssetHaengtAenderungszeitAn(): void
    {
        $vorlage = $this->twig->createTemplate("{{ asset('css/style.css') }} {{ asset('fehlt.css') }}");
        self::assertMatchesRegularExpression('~^css/style\.css\?v=\d+ fehlt\.css$~', $vorlage->render());
    }
}
