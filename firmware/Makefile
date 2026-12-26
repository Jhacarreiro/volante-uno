CC = avr-gcc
CFLAGS = -mmcu=atmega328p -std=gnu11 -Os -Wall -Wextra -Werror

wheel.hex: wheel.elf
	avr-objcopy -O ihex -R .eeprom $< $@

wheel.elf: wheel.c
	$(CC) $(CFLAGS) -o $@ $<
	avr-size $@
