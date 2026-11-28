/**
 * Detalle de una publicación (UC-03 paso 7). Pública. GET /api/v1/publicaciones/{id}.
 * "Escribir" y "WhatsApp" (RF-04) solo para el comprador, mientras la cosecha está PUBLICADA.
 */
import { api } from '../api.js';
import { obtenerSesion } from '../comun/sesion.js';
import { mostrarAlerta } from '../comun/formulario.js';
import { fechaCorta, soles } from './borrador.js';
import { etiquetaVence, textoCalificacion, textoDisponible, titulo } from './resultado.js';
import { botonesContacto, puedeContactar } from '../mensajeria/contacto.js';
import { mostrarReputacion } from '../venta/reputacion.js';

const id = new URLSearchParams(window.location.search).get('id');

// Vuelve a la búsqueda con sus filtros, si se llegó desde ella
if (document.referrer.includes('/pages/publicacion/buscar.html')) {
    document.getElementById('volver').href = document.referrer;
}

function poner(idElemento, texto) {
    document.getElementById(idElemento).textContent = texto;
}

async function cargar() {
    if (!id || !/^\d+$/.test(id)) {
        mostrarAlerta(document.getElementById('alerta'), 'La publicación no existe.', 'error');
        return;
    }
    try {
        const p = await api.get(`/publicaciones/${id}`);
        document.title = `${titulo(p)} · AgroConecta`;
        poner('titulo', titulo(p));
        if (p.diasRestantes !== null) {
            document.getElementById('vence').replaceChildren(etiquetaVence(p));
        }
        poner('precio-unidad', `${soles(p.precioUnitario)} por ${p.unidad.toLowerCase()}`);
        poner('precio-kilo', `≈ ${soles(p.precioKg)} por kilo`);
        poner('disponible', textoDisponible(p));
        poner('lugar', `${p.distrito}, provincia de ${p.provincia}`);
        poner('cosecha', fechaCorta(p.fechaCosecha));
        poner('limite', fechaCorta(p.fechaLimite));
        poner('agricultor', `${p.agricultor} · ${textoCalificacion(p)}`);
        if (p.estado === 'PUBLICADA' && puedeContactar()) {
            document.getElementById('contacto').replaceChildren(botonesContacto(p.id, (mensaje) => {
                mostrarAlerta(document.getElementById('alerta'), mensaje, 'error');
                document.getElementById('alerta').focus();
            }));
        } else if (p.estado === 'PUBLICADA' && !obtenerSesion()) {
            const aviso = document.createElement('p');
            aviso.className = 'ac-suave';
            aviso.textContent = 'Para contactar al agricultor, inicie sesión como comprador.';
            document.getElementById('contacto').replaceChildren(aviso);
        }
        document.getElementById('detalle').hidden = false;
        mostrarReputacion(document.getElementById('reputacion'), p.idAgricultor,
            'Todavía no tiene calificaciones. Las recibe al terminar sus ventas.');
    } catch (e) {
        mostrarAlerta(document.getElementById('alerta'), e.message, 'error');
    }
}

cargar();
