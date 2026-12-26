/* Incremental steering wheel for a 16 MHz ATmega328P with an FTDI serial interface.
   UART D0/D1 reserved. Open-collector quadrature on D2/D3, 5 V pullups.
   Buttons share D5 (low) and return on SCK, MOSI, MISO and D4.
   Frame at 100 Hz, 20 bytes little endian. CRC-16/Modbus on bytes 0..17. */
#ifndef F_CPU
#define F_CPU 16000000UL
#endif
#include <avr/io.h>
#include <avr/interrupt.h>
#include <util/atomic.h>
#include <util/crc16.h>
#include <stdint.h>

#if !defined(__AVR_ATmega328P__) || F_CPU != 16000000UL
#error Requires a 16 MHz ATmega328P
#endif

static volatile uint32_t position;
static volatile uint8_t invalid;
static uint8_t last_ab;
static const int8_t delta[] = {0,1,-1,0, -1,0,0,1, 1,0,0,-1, 0,-1,1,0};

ISR(PCINT2_vect) {
    uint8_t ab = (PIND >> 2) & 3;
    if ((last_ab ^ ab) == 3) ++invalid;
    position += delta[(last_ab << 2) | ab];
    last_ab = ab;
}

static uint16_t convert(void) {
    ADCSRA |= _BV(ADSC);
    while (ADCSRA & _BV(ADSC)) {}
    return ADC;
}

static uint16_t read_axis(uint8_t n) {
    ADMUX = _BV(REFS0) | n;
    (void)convert();
    uint16_t total = 0;
    for (uint8_t k = 0; k < 4; k++) total += convert();
    return (total + 2) / 4;
}

static uint8_t buttons(void) {
    const uint8_t b = ~PINB, d = ~PIND;
    return (((b >> PB5) & 1) << 0) | (((b >> PB3) & 1) << 1)
         | (((b >> PB4) & 1) << 2) | (((d >> PD4) & 1) << 3);
}

typedef struct __attribute__((packed)) {
    uint8_t header[2], sequence, buttons;
    uint32_t position;
    uint16_t adc[4];
    uint8_t invalid, reserved;
    uint16_t crc;
} Report;
_Static_assert(sizeof(Report) == 20, "Frame size mismatch");

int main(void) {
    /* Explicitly clear any LED output left by the bootloader. */
    DDRB = 0;
    PORTB = _BV(PB3) | _BV(PB4) | _BV(PB5);
    PORTD = _BV(PD2) | _BV(PD3) | _BV(PD4);
    DDRD = _BV(PD5);
    DIDR0 = 0x0F;
    ADCSRA = _BV(ADEN) | _BV(ADPS2) | _BV(ADPS1) | _BV(ADPS0);
    UCSR0A = _BV(U2X0);
    UBRR0 = 16;  /* 115200 at 16 MHz, double speed */
    UCSR0C = _BV(UCSZ01) | _BV(UCSZ00);
    UCSR0B = _BV(TXEN0);
    PCMSK2 = _BV(PCINT18) | _BV(PCINT19);
    PCIFR = _BV(PCIF2);
    PCICR = _BV(PCIE2);
    last_ab = (PIND >> 2) & 3;
    TCCR1A = 0;
    OCR1A = 2499;  /* 16 MHz / 64 / 2500 = 100 Hz */
    TCCR1B = _BV(WGM12) | _BV(CS11) | _BV(CS10);
    sei();
    Report report = {.header = {0x57,0x39}};
    uint8_t previous = 0;
    for (;;) {
        while (!(TIFR1 & _BV(OCF1A))) {}
        TIFR1 = _BV(OCF1A);
        for (uint8_t i = 0; i < 4; i++) report.adc[i] = read_axis(i);
        uint8_t now = buttons();
        report.buttons = (now & previous) | (report.buttons & (now ^ previous));
        previous = now;
        ATOMIC_BLOCK(ATOMIC_RESTORESTATE) {
            report.position = position;
            report.invalid = invalid;
        }
        ++report.sequence;
        uint8_t *data = (uint8_t *)&report;
        uint16_t crc = 0xFFFF;
        for (uint8_t i = 0; i < sizeof report - 2; i++) crc = _crc16_update(crc, data[i]);
        report.crc = crc;
        for (uint8_t i = 0; i < sizeof report; i++) {
            while (!(UCSR0A & _BV(UDRE0))) {}
            UDR0 = data[i];
        }
    }
}
