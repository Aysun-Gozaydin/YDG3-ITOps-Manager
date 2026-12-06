// Kategori spec_type'ina göre dinamik teknik özellik alanları (backend SpecRequest ile aynı adlar).
// type: text | number | select | checkbox

const opts = (pairs) => pairs.map(([value, label]) => ({ value, label }));

export const SPEC_FIELDS = {
  COMPUTER: [
    { name: 'computerKind', label: 'Bilgisayar türü', type: 'select', required: true,
      options: opts([['LAPTOP', 'Dizüstü'], ['DESKTOP', 'Masaüstü'], ['SERVER', 'Sunucu']]) },
    { name: 'cpu', label: 'İşlemci', type: 'text', placeholder: 'Intel Core i7-1365U' },
    { name: 'ramGb', label: 'RAM (GB)', type: 'number' },
    { name: 'storageGb', label: 'Depolama (GB)', type: 'number' },
    { name: 'storageType', label: 'Depolama türü', type: 'select', options: opts([['SSD', 'SSD'], ['NVME', 'NVMe'], ['HDD', 'HDD']]) },
    { name: 'osName', label: 'İşletim sistemi', type: 'text', placeholder: 'Windows' },
    { name: 'osVersion', label: 'Sürüm', type: 'text', placeholder: '11 Pro' },
  ],
  PRINTER: [
    { name: 'printerType', label: 'Yazıcı türü', type: 'select', required: true,
      options: opts([['LASER', 'Lazer'], ['INKJET', 'Mürekkep püskürtmeli'], ['DOT_MATRIX', 'Nokta vuruşlu'], ['MULTIFUNCTION', 'Çok fonksiyonlu']]) },
    { name: 'ipAddress', label: 'IP adresi', type: 'text', placeholder: '10.0.0.25' },
    { name: 'color', label: 'Renkli baskı', type: 'checkbox' },
    { name: 'duplex', label: 'Çift taraflı baskı', type: 'checkbox' },
  ],
  NETWORK: [
    { name: 'deviceType', label: 'Cihaz türü', type: 'select', required: true,
      options: opts([['SWITCH', 'Switch'], ['ROUTER', 'Router'], ['ACCESS_POINT', 'Erişim noktası'], ['FIREWALL', 'Güvenlik duvarı']]) },
    { name: 'portCount', label: 'Port sayısı', type: 'number' },
    { name: 'ipAddress', label: 'IP adresi', type: 'text', placeholder: '10.0.0.1' },
    { name: 'macAddress', label: 'MAC adresi', type: 'text', placeholder: 'AA:BB:CC:DD:EE:FF' },
    { name: 'firmwareVersion', label: 'Firmware', type: 'text' },
  ],
  MONITOR: [
    { name: 'screenSizeInch', label: 'Ekran (inç)', type: 'number', required: true, step: '0.1' },
    { name: 'resolution', label: 'Çözünürlük', type: 'text', placeholder: '2560x1440' },
    { name: 'panelType', label: 'Panel', type: 'select', options: opts([['IPS', 'IPS'], ['VA', 'VA'], ['TN', 'TN'], ['OLED', 'OLED']]) },
  ],
  NONE: [],
};

/** Formdaki teknik özellik değerlerini API gövdesine çevirir (boş -> null, sayı -> Number). */
export function specPayload(specType, values) {
  const fields = SPEC_FIELDS[specType] ?? [];
  if (!fields.length) return null;
  const out = {};
  fields.forEach((f) => {
    const v = values?.[f.name];
    if (f.type === 'checkbox') out[f.name] = Boolean(v);
    else if (f.type === 'number') out[f.name] = v === '' || v == null ? null : Number(v);
    else out[f.name] = v === '' || v == null ? null : v;
  });
  return out;
}

/** Detaydaki specs nesnesini okunur satırlara çevirir. */
export function specRows(specType, specs) {
  return (SPEC_FIELDS[specType] ?? []).map((f) => {
    let v = specs?.[f.name];
    if (f.type === 'checkbox') v = v ? 'Evet' : 'Hayır';
    else if (f.type === 'select') v = f.options.find((o) => o.value === v)?.label ?? v;
    return { label: f.label, value: v ?? '—' };
  });
}
