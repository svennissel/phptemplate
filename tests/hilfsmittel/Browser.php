<?php
/**
 * Minimaler HTTP-Client für Integrationstests: merkt sich Cookies, folgt keinen Weiterleitungen.
 */
final class Browser
{
    /** @var array<string, string> */
    public array $cookies = [];
    public int $status = 0;
    public string $inhalt = '';
    public string $ziel = '';
    /** @var list<string> */
    public array $setCookie = [];

    public function __construct(
        private readonly string $basis = 'http://einkauf.test/',
        private readonly string $zugang = '',
        private readonly string $geraet = '',
    ) {}

    public function get(string $pfad): self
    {
        return $this->anfrage($pfad, []);
    }

    /** @param array<string, mixed> $felder */
    public function post(string $pfad, array $felder): self
    {
        return $this->anfrage($pfad, [CURLOPT_POST => true, CURLOPT_POSTFIELDS => $felder]);
    }

    public function json(string $pfad, string $inhalt): self
    {
        return $this->anfrage($pfad, [
            CURLOPT_POST => true,
            CURLOPT_POSTFIELDS => $inhalt,
        ]);
    }

    public function daten(): mixed
    {
        return json_decode($this->inhalt, true, 512, JSON_THROW_ON_ERROR);
    }

    /** @param array<int, mixed> $optionen */
    private function anfrage(string $pfad, array $optionen): self
    {
        $this->setCookie = [];
        $this->ziel = '';
        $curl = curl_init($this->basis . $pfad);
        curl_setopt_array($curl, $optionen + [
            CURLOPT_RETURNTRANSFER => true,
            CURLOPT_TIMEOUT => 10,
            CURLOPT_HTTPHEADER => array_merge(
                $this->zugang === '' ? [] : ['X-Einkauf-Zugang: ' . $this->zugang],
                $this->geraet === '' ? [] : ['X-Einkauf-Geraet: ' . $this->geraet],
            ),
            CURLOPT_COOKIE => http_build_query($this->cookies, '', '; ', PHP_QUERY_RFC3986),
            CURLOPT_HEADERFUNCTION => function ($curl, string $zeile): int {
                if (stripos($zeile, 'Location:') === 0) {
                    $this->ziel = trim(substr($zeile, 9));
                }
                if (preg_match('/^Set-Cookie:\s*([^=]+)=([^;]*)/i', $zeile, $treffer)) {
                    $this->setCookie[] = trim($zeile);
                    $this->cookies[$treffer[1]] = urldecode($treffer[2]);
                    if ($treffer[2] === '' || $treffer[2] === 'deleted') {
                        unset($this->cookies[$treffer[1]]);
                    }
                }
                return strlen($zeile);
            },
        ]);
        $antwort = curl_exec($curl);
        if (!is_string($antwort)) {
            throw new RuntimeException('Keine Antwort von ' . $pfad . ': ' . curl_error($curl));
        }
        $this->inhalt = $antwort;
        $this->status = (int) curl_getinfo($curl, CURLINFO_RESPONSE_CODE);
        return $this;
    }
}
