const WHATSAPP_ADMINISTRADOR = '51989234657';

export function enlaceWhatsappAdministrador(mensaje) {
    return `https://wa.me/${WHATSAPP_ADMINISTRADOR}?text=${encodeURIComponent(mensaje)}`;
}
